package tn.esprit.splitpay.settlement.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.settlement.dto.CompensationRequest;
import tn.esprit.splitpay.settlement.dto.CompensationResponse;
import tn.esprit.splitpay.settlement.dto.DebtMapper;
import tn.esprit.splitpay.settlement.entity.*;
import tn.esprit.splitpay.settlement.exception.*;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Phase 11, cross-debt compensation. If A owes B 50 and B owes A 30, one user action records a
 * COMPENSATION repayment of 30 on each debt, both COMPLETED in one transaction: A owes B 20, B's debt
 * is SETTLED. No wallet call, no money moves. Never runs automatically.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CompensationService {

    private final DebtRepository debtRepository;
    private final RepaymentRepository repaymentRepository;
    private final DebtService debtService;
    private final RepaymentService repaymentService;

    @Transactional
    public CompensationResponse compensate(UUID userId, UUID groupId, CompensationRequest req) {
        String key = req.idempotencyKey() != null && !req.idempotencyKey().isBlank()
                ? req.idempotencyKey() : UUID.randomUUID().toString();
        String keyA = key + "-A";
        String keyB = key + "-B";

        Optional<Repayment> previousA = repaymentRepository.findByIdempotencyKey(keyA);
        if (previousA.isPresent()) {
            return replay(userId, req, previousA.get(), repaymentRepository.findByIdempotencyKey(keyB).orElseThrow());
        }

        if (Objects.equals(req.debtA(), req.debtB())) {
            throw new BadRequestException("debtA and debtB must be two different debts");
        }
        // Lock both debts (bumps @Version), always in id order
        Debt first = lock(Math.min(req.debtA(), req.debtB()));
        Debt second = lock(Math.max(req.debtA(), req.debtB()));
        Debt a = first.getId().equals(req.debtA()) ? first : second;
        Debt b = a == first ? second : first;

        if (!Objects.equals(a.getGroupId(), groupId) || !Objects.equals(b.getGroupId(), groupId)) {
            throw new BadRequestException("Both debts must belong to group " + groupId);
        }
        if (!Objects.equals(a.getDebtorId(), b.getCreditorId()) || !Objects.equals(a.getCreditorId(), b.getDebtorId())) {
            throw new BadRequestException("The debts must be opposite: A owes B on one, B owes A on the other");
        }
        if (!Objects.equals(userId, a.getDebtorId()) && !Objects.equals(userId, a.getCreditorId())) {
            throw new ForbiddenActionException("Only one of the two members involved can compensate these debts");
        }
        if (!Objects.equals(a.getCurrency(), b.getCurrency())) {
            throw new BadRequestException("Debts in different currencies cannot be compensated");
        }
        if (a.getStatus().isFinal() || b.getStatus().isFinal()) {
            throw new InvalidStateException("Both debts must still be open");
        }

        // Pending repayments are held back, exactly as for a normal repayment (rule 2)
        BigDecimal amount = debtService.payableAmount(a).min(debtService.payableAmount(b));
        if (amount.signum() <= 0) {
            throw new InvalidStateException("Nothing to compensate: one of the debts has no payable amount");
        }

        Repayment ra = completedCompensation(a, amount, keyA);
        Repayment rb = completedCompensation(b, amount, keyB);
        log.info("Compensated debts {} and {} for {} {}", a.getId(), b.getId(), amount, a.getCurrency());
        return response(amount, a, b, ra, rb);
    }

    private Repayment completedCompensation(Debt debt, BigDecimal amount, String key) {
        Repayment r = new Repayment();
        r.setDebt(debt);
        r.setPayerId(debt.getDebtorId());
        r.setAmount(amount);
        r.setPaymentMethod(PaymentMethod.COMPENSATION);
        r.setStatus(RepaymentStatus.PENDING);
        r.setIdempotencyKey(key);
        r.setPaymentDate(LocalDateTime.now());
        r = repaymentRepository.save(r);
        repaymentService.applyCompleted(r);   // same central rule as cash and wallet
        return r;
    }

    private CompensationResponse replay(UUID userId, CompensationRequest req, Repayment ra, Repayment rb) {
        Debt a = ra.getDebt();
        Debt b = rb.getDebt();
        if (!Objects.equals(a.getId(), req.debtA()) || !Objects.equals(b.getId(), req.debtB())) {
            throw new InvalidStateException("This idempotencyKey was already used for other debts");
        }
        DebtService.requireParty(a, userId);
        return response(ra.getAmount(), a, b, ra, rb);
    }

    private CompensationResponse response(BigDecimal amount, Debt a, Debt b, Repayment ra, Repayment rb) {
        return new CompensationResponse(amount, a.getCurrency(),
                DebtMapper.toResponse(a, debtService.payableAmount(a), null),
                DebtMapper.toResponse(b, debtService.payableAmount(b), null),
                DebtMapper.toResponse(ra), DebtMapper.toResponse(rb));
    }

    private Debt lock(Long id) {
        return debtRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Debt " + id + " not found"));
    }
}
