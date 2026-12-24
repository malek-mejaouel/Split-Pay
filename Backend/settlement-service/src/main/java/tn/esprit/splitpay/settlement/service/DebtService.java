package tn.esprit.splitpay.settlement.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.splitpay.settlement.client.ExpenseDto;
import tn.esprit.splitpay.settlement.client.ExpenseGateway;
import tn.esprit.splitpay.settlement.dto.*;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.entity.RepaymentStatus;
import tn.esprit.splitpay.settlement.exception.*;
import tn.esprit.splitpay.settlement.messaging.events.DebtOverdueEvent;
import tn.esprit.splitpay.settlement.messaging.events.DebtOverduePayload;
import tn.esprit.splitpay.settlement.messaging.events.ExpenseSplitConfirmedPayload;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class DebtService {

    private final DebtRepository debtRepository;
    private final RepaymentRepository repaymentRepository;
    private final ExpenseGateway expenseGateway;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;

    @Value("${settlement.default-due-days:30}")
    private int defaultDueDays;

    // ---------------------------------------------------------------- CRUD

    /** Manual debt: the caller is the creditor (rule 1). */
    @Transactional
    public DebtResponse create(UUID creditorId, CreateDebtRequest req) {
        if (Objects.equals(creditorId, req.debtorId())) {
            throw new BadRequestException("Debtor and creditor must be different");
        }
        Debt debt = new Debt();
        debt.setGroupId(req.groupId());
        debt.setExpenseId(null);
        debt.setCreditorId(creditorId);
        debt.setDebtorId(req.debtorId());
        debt.setOriginalAmount(req.originalAmount());
        debt.setRemainingAmount(req.originalAmount());
        debt.setCurrency(req.currency() != null ? req.currency() : "TND");
        debt.setDescription(req.description());
        debt.setDueDate(req.dueDate() != null ? req.dueDate() : LocalDate.now().plusDays(defaultDueDays));
        debt.setStatus(DebtStatus.PENDING);
        debt = debtRepository.save(debt);
        return DebtMapper.toResponse(debt, debt.getRemainingAmount(), null);
    }

    @Transactional(readOnly = true)
    public List<DebtResponse> list(UUID userId, UUID groupId, DebtStatus status, DebtRole role) {
        boolean asDebtor = role == null || role == DebtRole.DEBTOR;
        boolean asCreditor = role == null || role == DebtRole.CREDITOR;
        return debtRepository.search(userId, asDebtor, asCreditor, groupId, status).stream()
                .map(d -> DebtMapper.toResponse(d, null, null))
                .toList();
    }

    /** One debt with its repayments; debtor or creditor only. */
    @Transactional(readOnly = true)
    public DebtResponse get(UUID userId, Long debtId) {
        Debt debt = load(debtId);
        requireParty(debt, userId);
        return withRepayments(debt);
    }

    private DebtResponse withRepayments(Debt debt) {
        return DebtMapper.toResponse(debt, payableAmount(debt),
                repaymentRepository.findByDebtIdOrderByPaymentDateDesc(debt.getId()));
    }

    /** Rule 5: dueDate and description; originalAmount only on a manual debt with no COMPLETED repayment. */
    @Transactional
    public DebtResponse update(UUID userId, Long debtId, UpdateDebtRequest req) {
        Debt debt = load(debtId);
        requireCreditor(debt, userId, "Only the creditor can modify a debt");
        return applyUpdate(debt, req);
    }

    private DebtResponse applyUpdate(Debt debt, UpdateDebtRequest req) {
        Long debtId = debt.getId();
        if (debt.getStatus().isFinal()) {
            throw new InvalidStateException("A " + debt.getStatus() + " debt cannot be modified");
        }
        if (req.originalAmount() != null && req.originalAmount().compareTo(debt.getOriginalAmount()) != 0) {
            if (!debt.isManual()) {
                throw new InvalidStateException("The amount of an expense-based debt belongs to Expense");
            }
            if (repaymentRepository.existsByDebtIdAndStatusIn(debtId, List.of(RepaymentStatus.COMPLETED))) {
                throw new InvalidStateException("The amount cannot change after a completed repayment");
            }
            BigDecimal pending = repaymentRepository.sumPending(debtId);
            if (req.originalAmount().compareTo(pending) < 0) {
                throw new InvalidStateException("The new amount is lower than the pending repayments (" + pending + ")");
            }
            debt.setOriginalAmount(req.originalAmount());
            debt.setRemainingAmount(req.originalAmount());
        }
        if (req.description() != null) {
            debt.setDescription(req.description());
        }
        if (req.dueDate() != null) {
            debt.setDueDate(req.dueDate());
            // An OVERDUE debt whose due date is pushed back is open again
            if (debt.getStatus() == DebtStatus.OVERDUE && !req.dueDate().isBefore(LocalDate.now())) {
                debt.setStatus(debt.getRemainingAmount().compareTo(debt.getOriginalAmount()) < 0
                        ? DebtStatus.PARTIALLY_PAID : DebtStatus.PENDING);
            }
        }
        return DebtMapper.toResponse(debt, payableAmount(debt), null);
    }

    /** Rule 6: soft cancel (forgive), creditor only, no COMPLETED or PENDING repayment. */
    @Transactional
    public DebtResponse cancel(UUID userId, Long debtId) {
        Debt debt = load(debtId);
        requireCreditor(debt, userId, "Only the creditor can cancel a debt");
        return applyCancel(debt);
    }

    private DebtResponse applyCancel(Debt debt) {
        if (debt.getStatus().isFinal()) {
            throw new InvalidStateException("The debt is already " + debt.getStatus());
        }
        if (repaymentRepository.existsByDebtIdAndStatusIn(debt.getId(),
                List.of(RepaymentStatus.COMPLETED, RepaymentStatus.PENDING))) {
            throw new InvalidStateException("A debt with a completed or pending repayment cannot be cancelled");
        }
        debt.setStatus(DebtStatus.CANCELLED);
        return DebtMapper.toResponse(debt, BigDecimal.ZERO, null);
    }

    // ---------------------------------------------------------------- Admin
    // No party check: /api/settlements/admin/** is restricted to ROLE_ADMIN by SecurityConfig.
    // Rules 5 to 7 (amounts, repayments, final states) still apply.

    /** Every debt of the application, newest first. */
    @Transactional(readOnly = true)
    public List<DebtResponse> listAll() {
        return debtRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt", "id")).stream()
                .map(d -> DebtMapper.toResponse(d, null, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public DebtResponse getAsAdmin(Long debtId) {
        return withRepayments(load(debtId));
    }

    @Transactional
    public DebtResponse updateAsAdmin(Long debtId, UpdateDebtRequest req) {
        return applyUpdate(load(debtId), req);
    }

    @Transactional
    public DebtResponse cancelAsAdmin(Long debtId) {
        return applyCancel(load(debtId));
    }

    /** Rule 2: payable = remaining - sum of PENDING repayments. */
    public BigDecimal payableAmount(Debt debt) {
        if (debt.getStatus().isFinal()) {
            return BigDecimal.ZERO;
        }
        BigDecimal payable = debt.getRemainingAmount().subtract(repaymentRepository.sumPending(debt.getId()));
        return payable.signum() < 0 ? BigDecimal.ZERO : payable;
    }

    /** Internal endpoint for Wallet: no user check. */
    @Transactional(readOnly = true)
    public PayableResponse getPayable(Long debtId) {
        Debt debt = load(debtId);
        BigDecimal pending = repaymentRepository.sumPending(debtId);
        return new PayableResponse(debt.getId(), debt.getDebtorId(), debt.getCreditorId(), debt.getStatus(),
                debt.getRemainingAmount(), pending, payableAmount(debt), debt.getCurrency());
    }

    // ---------------------------------------------------------------- Overdue (rule 4)

    @Transactional
    public int markOverdueDebts() {
        List<Debt> late = debtRepository.findByStatusInAndDueDateBefore(
                List.of(DebtStatus.PENDING, DebtStatus.PARTIALLY_PAID), LocalDate.now());
        for (Debt d : late) {
            d.setStatus(DebtStatus.OVERDUE);
            events.publishEvent(new DebtOverdueEvent(new DebtOverduePayload(d.getId(), d.getGroupId(),
                    d.getDebtorId(), d.getCreditorId(), d.getRemainingAmount(), d.getDueDate())));
        }
        return late.size();
    }

    // ---------------------------------------------------------------- From Expense

    /**
     * ExpenseSplitConfirmed: take the shares from the event. Expense only shows an expense to the members of
     * its group and a listener has no user identity, so it is called only when the event carries no shares
     * (no DB transaction held during the remote call). Then save one Debt per share where memberId != payerId, all in one transaction. Idempotent.
     */
    public int createDebtsFromExpense(ExpenseSplitConfirmedPayload event) {
        if (debtRepository.existsByExpenseId(event.expenseId())) {
            log.info("Debts for expense {} already exist, ignoring duplicate event", event.expenseId());
            return 0;
        }
        ExpenseDto expense = event.shares() != null && !event.shares().isEmpty()
                ? new ExpenseDto(event.expenseId(), event.groupId(), event.payerId(), event.title(),
                        event.totalAmount(), event.currency(), null, event.shares())
                : expenseGateway.getExpenseWithShares(event.expenseId());
        if (expense.shares() == null || expense.shares().isEmpty()) {
            throw new BadRequestException("Expense " + event.expenseId() + " has no shares");
        }
        BigDecimal total = expense.amount() != null ? expense.amount() : event.totalAmount();
        BigDecimal sum = expense.shares().stream().map(ExpenseDto.ShareDto::amountDue)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total == null || sum.compareTo(total) != 0) {
            throw new BadRequestException("Shares of expense " + event.expenseId() + " add up to " + sum
                    + " instead of " + total);
        }
        UUID payerId = expense.payerId() != null ? expense.payerId() : event.payerId();
        UUID groupId = expense.groupId() != null ? expense.groupId() : event.groupId();
        String expenseId = expense.id() != null ? expense.id() : event.expenseId();
        String currency = expense.currency() != null ? expense.currency()
                : (event.currency() != null ? event.currency() : "TND");

        try {
            Integer created = transactionTemplate.execute(status -> {
                List<Debt> debts = new ArrayList<>();
                for (ExpenseDto.ShareDto share : expense.shares()) {
                    if (Objects.equals(share.memberId(), payerId) || share.amountDue() == null
                            || share.amountDue().signum() <= 0) {
                        continue;
                    }
                    Debt d = new Debt();
                    d.setGroupId(groupId);
                    d.setExpenseId(expenseId);
                    d.setCreditorId(payerId);
                    d.setDebtorId(share.memberId());
                    d.setOriginalAmount(share.amountDue());
                    d.setRemainingAmount(share.amountDue());
                    d.setCurrency(currency);
                    d.setDescription(expense.title());
                    d.setDueDate(LocalDate.now().plusDays(defaultDueDays));
                    d.setStatus(DebtStatus.PENDING);
                    debts.add(d);
                }
                debtRepository.saveAllAndFlush(debts);
                return debts.size();
            });
            log.info("Created {} debts for expense {}", created, event.expenseId());
            return created == null ? 0 : created;
        } catch (DataIntegrityViolationException duplicate) {
            // Same event delivered twice concurrently: uq_debt_expense blocked the second insert
            log.info("Duplicate debts for expense {} blocked by uq_debt_expense", event.expenseId());
            return 0;
        }
    }

    // ---------------------------------------------------------------- helpers

    Debt load(Long debtId) {
        return debtRepository.findById(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Debt " + debtId + " not found"));
    }

    static void requireParty(Debt debt, UUID userId) {
        if (!Objects.equals(debt.getDebtorId(), userId) && !Objects.equals(debt.getCreditorId(), userId)) {
            throw new ForbiddenActionException("Only the debtor or the creditor can access this debt");
        }
    }

    static void requireCreditor(Debt debt, UUID userId, String message) {
        if (!Objects.equals(debt.getCreditorId(), userId)) {
            throw new ForbiddenActionException(message);
        }
    }

    static void requireDebtor(Debt debt, UUID userId, String message) {
        if (!Objects.equals(debt.getDebtorId(), userId)) {
            throw new ForbiddenActionException(message);
        }
    }
}
