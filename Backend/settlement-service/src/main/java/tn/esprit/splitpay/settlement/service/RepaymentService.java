package tn.esprit.splitpay.settlement.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.splitpay.settlement.client.*;
import tn.esprit.splitpay.settlement.dto.*;
import tn.esprit.splitpay.settlement.entity.*;
import tn.esprit.splitpay.settlement.exception.*;
import tn.esprit.splitpay.settlement.messaging.events.*;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class RepaymentService {

    public static final String REJECTED_BY_CREDITOR = "REJECTED_BY_CREDITOR";
    public static final String WALLET_UNAVAILABLE = "WALLET_UNAVAILABLE";
    private static final Pattern REFERENCE = Pattern.compile("^REPAYMENT-(\\d+)$");

    private final DebtRepository debtRepository;
    private final RepaymentRepository repaymentRepository;
    private final DebtService debtService;
    private final WalletGateway walletGateway;
    private final FraudGateway fraudGateway;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;

    // ---------------------------------------------------------------- create

    /**
     * Not @Transactional on purpose: for WALLET the remote call happens between two short transactions
     * (1: save PENDING, then call Wallet, 2: save transactionId or FAILED).
     */
    public RepaymentResponse create(UUID userId, Long debtId, CreateRepaymentRequest req) {
        Optional<Repayment> existing = repaymentRepository.findByIdempotencyKey(req.idempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), userId, debtId);
        }
        if (req.paymentMethod() == PaymentMethod.COMPENSATION) {
            throw new BadRequestException("COMPENSATION repayments are created by the compensation feature only");
        }
        if (req.paymentMethod() == PaymentMethod.WALLET) {
            FraudAuthorizationResponse fraud = fraudGateway.authorize(userId);
            if (!fraud.authorized()) {
                throw new TransferRefusedException(fraud.reason() != null ? fraud.reason() : "WALLET_FLAGGED");
            }
        }

        Repayment saved;
        try {
            saved = transactionTemplate.execute(s -> createPending(userId, debtId, req));
        } catch (DataIntegrityViolationException e) {
            // Two identical requests raced on the UNIQUE idempotency_key: return the winner
            return repaymentRepository.findByIdempotencyKey(req.idempotencyKey())
                    .map(r -> replay(r, userId, debtId))
                    .orElseThrow(() -> e);
        }
        if (saved.getPaymentMethod() == PaymentMethod.CASH) {
            return DebtMapper.toResponse(saved);          // waits for the creditor's confirmation
        }
        return requestWalletTransfer(saved);
    }

    private Repayment createPending(UUID userId, Long debtId, CreateRepaymentRequest req) {
        // Bumps the debt @Version: two concurrent repayments cannot both pass the payable check
        Debt debt = debtRepository.findByIdForUpdate(debtId)
                .orElseThrow(() -> new ResourceNotFoundException("Debt " + debtId + " not found"));
        DebtService.requireDebtor(debt, userId, "Only the debtor can repay this debt");
        if (debt.getStatus().isFinal()) {
            throw new InvalidStateException("Cannot repay a " + debt.getStatus() + " debt");
        }
        BigDecimal payable = debtService.payableAmount(debt);
        if (req.amount().compareTo(payable) > 0) {
            throw new AmountExceedsPayableException("Amount " + req.amount() + " exceeds the payable amount " + payable);
        }
        Repayment r = new Repayment();
        r.setDebt(debt);
        r.setPayerId(userId);
        r.setAmount(req.amount());
        r.setPaymentMethod(req.paymentMethod());
        r.setStatus(RepaymentStatus.PENDING);
        r.setIdempotencyKey(req.idempotencyKey());
        r.setPaymentDate(req.paymentMethod() == PaymentMethod.CASH && req.paymentDate() != null
                ? req.paymentDate() : LocalDateTime.now());
        return repaymentRepository.save(r);
    }

    private RepaymentResponse requestWalletTransfer(Repayment r) {
        Debt d = r.getDebt();
        TransferRequest transfer = new TransferRequest(d.getDebtorId(), d.getCreditorId(), r.getAmount(),
                d.getCurrency(), r.walletReference(), r.getIdempotencyKey());
        Long id = r.getId();
        try {
            TransferResponse resp = walletGateway.requestTransfer(transfer);
            return transactionTemplate.execute(s -> {
                Repayment fresh = loadRepayment(id);
                // The Wallet event may already have arrived and set it
                if (fresh.getTransactionId() == null && resp != null && resp.transactionId() != null) {
                    fresh.setTransactionId(resp.transactionId());
                }
                return DebtMapper.toResponse(fresh);
            });
        } catch (TransferRefusedException e) {
            failWalletRepayment(id, e.getReason());
            throw e;                                                    // 422
        } catch (WalletTimeoutException e) {
            // Unknown outcome: stays PENDING; WalletTransferCompleted / Failed decides
            return transactionTemplate.execute(s -> DebtMapper.toResponse(loadRepayment(id)));
        } catch (ServiceUnavailableException | RemoteServiceException e) {
            failWalletRepayment(id, WALLET_UNAVAILABLE);
            throw new ServiceUnavailableException(e.getMessage());     // 503
        }
    }

    private void failWalletRepayment(Long id, String reason) {
        transactionTemplate.executeWithoutResult(s -> {
            Repayment fresh = loadRepayment(id);
            if (fresh.getStatus() == RepaymentStatus.PENDING) {
                fresh.setStatus(RepaymentStatus.FAILED);
                fresh.setFailureReason(reason);
            }
        });
    }

    private RepaymentResponse replay(Repayment r, UUID userId, Long debtId) {
        if (!Objects.equals(r.getDebt().getId(), debtId) || !Objects.equals(r.getPayerId(), userId)) {
            throw new InvalidStateException("This idempotencyKey was already used for another repayment");
        }
        return DebtMapper.toResponse(r);
    }

    // ---------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public RepaymentResponse get(UUID userId, Long repaymentId) {
        Repayment r = loadRepayment(repaymentId);
        DebtService.requireParty(r.getDebt(), userId);
        return DebtMapper.toResponse(r);
    }

    @Transactional(readOnly = true)
    public List<RepaymentResponse> listForDebt(UUID userId, Long debtId) {
        Debt debt = debtService.load(debtId);
        DebtService.requireParty(debt, userId);
        return repaymentRepository.findByDebtIdOrderByPaymentDateDesc(debtId).stream()
                .map(DebtMapper::toResponse).toList();
    }

    // ---------------------------------------------------------------- cash lifecycle

    /** Debtor changes amount/date of a PENDING cash repayment. */
    @Transactional
    public RepaymentResponse modify(UUID userId, Long repaymentId, UpdateRepaymentRequest req) {
        Repayment r = loadRepayment(repaymentId);
        Debt debt = debtRepository.findByIdForUpdate(r.getDebt().getId()).orElseThrow();
        DebtService.requireDebtor(debt, userId, "Only the debtor can modify a repayment");
        requirePendingCash(r, "modified");
        if (req.amount() != null) {
            // This repayment's own amount is in the pending sum: give it back before comparing
            BigDecimal payable = debtService.payableAmount(debt).add(r.getAmount());
            if (req.amount().compareTo(payable) > 0) {
                throw new AmountExceedsPayableException("Amount " + req.amount() + " exceeds the payable amount " + payable);
            }
            r.setAmount(req.amount());
        }
        if (req.paymentDate() != null) {
            r.setPaymentDate(req.paymentDate());
        }
        return DebtMapper.toResponse(r);
    }

    /** Debtor cancels a PENDING cash repayment. */
    @Transactional
    public RepaymentResponse cancel(UUID userId, Long repaymentId) {
        Repayment r = loadRepayment(repaymentId);
        DebtService.requireDebtor(r.getDebt(), userId, "Only the debtor can cancel a repayment");
        requirePendingCash(r, "cancelled");
        r.setStatus(RepaymentStatus.CANCELLED);
        return DebtMapper.toResponse(r);
    }

    /** Creditor confirms a cash repayment -> COMPLETED. */
    @Transactional
    public RepaymentResponse confirm(UUID userId, Long repaymentId) {
        Repayment r = loadRepayment(repaymentId);
        DebtService.requireCreditor(r.getDebt(), userId, "Only the creditor can confirm a repayment");
        requirePendingCash(r, "confirmed");
        applyCompleted(r);
        return DebtMapper.toResponse(r);
    }

    /** Creditor rejects a cash repayment -> FAILED (REJECTED_BY_CREDITOR). */
    @Transactional
    public RepaymentResponse reject(UUID userId, Long repaymentId) {
        Repayment r = loadRepayment(repaymentId);
        DebtService.requireCreditor(r.getDebt(), userId, "Only the creditor can reject a repayment");
        requirePendingCash(r, "rejected");
        r.setStatus(RepaymentStatus.FAILED);
        r.setFailureReason(REJECTED_BY_CREDITOR);
        return DebtMapper.toResponse(r);
    }

    // ---------------------------------------------------------------- Wallet events (idempotent)

    @Transactional
    public void markCompleted(WalletTransferPayload p) {
        Repayment r = findForWalletEvent(p);
        if (r.getStatus() != RepaymentStatus.PENDING) {
            log.info("Repayment {} already {}, ignoring WalletTransferCompleted", r.getId(), r.getStatus());
            return;
        }
        if (p.amount() != null && p.amount().compareTo(r.getAmount()) != 0) {
            throw new BadRequestException("WalletTransferCompleted amount " + p.amount()
                    + " does not match repayment " + r.getId() + " amount " + r.getAmount());
        }
        if (r.getTransactionId() == null && p.transactionId() != null) {
            r.setTransactionId(p.transactionId());
        }
        applyCompleted(r);
    }

    @Transactional
    public void markFailed(WalletTransferPayload p) {
        Repayment r = findForWalletEvent(p);
        if (r.getStatus() != RepaymentStatus.PENDING) {
            log.info("Repayment {} already {}, ignoring WalletTransferFailed", r.getId(), r.getStatus());
            return;
        }
        if (r.getTransactionId() == null && p.transactionId() != null) {
            r.setTransactionId(p.transactionId());
        }
        r.setStatus(RepaymentStatus.FAILED);
        r.setFailureReason(p.reason() != null ? p.reason() : "WALLET_TRANSFER_FAILED");
    }

    private Repayment findForWalletEvent(WalletTransferPayload p) {
        Optional<Repayment> found = Optional.empty();
        if (p.transactionId() != null) {
            found = repaymentRepository.findByTransactionId(p.transactionId());
        }
        if (found.isEmpty() && p.reference() != null) {
            Matcher m = REFERENCE.matcher(p.reference());
            if (m.matches()) {
                found = repaymentRepository.findById(Long.valueOf(m.group(1)));
            }
        }
        Repayment r = found.orElseThrow(() -> new ResourceNotFoundException(
                "No repayment for transactionId=" + p.transactionId() + ", reference=" + p.reference()));
        if (r.getPaymentMethod() != PaymentMethod.WALLET) {
            throw new BadRequestException("Repayment " + r.getId() + " is not a WALLET repayment");
        }
        return r;
    }

    // ---------------------------------------------------------------- the central rule (rule 3)

    /**
     * The single place where a repayment becomes COMPLETED: cash confirmation, the Wallet event and
     * compensation all go through here. Must run inside a transaction.
     */
    public void applyCompleted(Repayment r) {
        Debt debt = r.getDebt();
        if (debt.getStatus().isFinal()) {
            throw new InvalidStateException("Debt " + debt.getId() + " is already " + debt.getStatus());
        }
        BigDecimal remaining = debt.getRemainingAmount().subtract(r.getAmount());
        if (remaining.signum() < 0) {
            throw new AmountExceedsPayableException("Repayment " + r.getId() + " exceeds the remaining amount");
        }
        r.setStatus(RepaymentStatus.COMPLETED);
        r.setFailureReason(null);
        debt.setRemainingAmount(remaining);
        if (remaining.signum() == 0) {
            debt.setStatus(DebtStatus.SETTLED);
            debt.setSettledAt(LocalDateTime.now());
            events.publishEvent(new DebtSettledEvent(new DebtSettledPayload(debt.getId(), debt.getGroupId(),
                    debt.getDebtorId(), debt.getCreditorId(), debt.getOriginalAmount(), debt.getSettledAt())));
        } else {
            if (debt.getStatus() != DebtStatus.OVERDUE) {     // a partial payment keeps an OVERDUE debt OVERDUE
                debt.setStatus(DebtStatus.PARTIALLY_PAID);
            }
            events.publishEvent(new DebtPartiallyPaidEvent(new DebtPartiallyPaidPayload(debt.getId(),
                    debt.getGroupId(), debt.getDebtorId(), debt.getCreditorId(), r.getAmount(), remaining)));
        }
    }

    // ---------------------------------------------------------------- helpers

    private Repayment loadRepayment(Long id) {
        return repaymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repayment " + id + " not found"));
    }

    private static void requirePendingCash(Repayment r, String action) {
        if (r.getPaymentMethod() != PaymentMethod.CASH) {
            throw new InvalidStateException("A " + r.getPaymentMethod() + " repayment cannot be " + action);
        }
        if (r.getStatus() != RepaymentStatus.PENDING) {
            throw new InvalidStateException("A " + r.getStatus() + " repayment cannot be " + action);
        }
    }
}
