package com.splitpay.budget.wallet.service;

import com.splitpay.budget.wallet.config.WalletProperties;
import com.splitpay.budget.wallet.dto.PageResponse;
import com.splitpay.budget.wallet.dto.TransactionResponse;
import com.splitpay.budget.wallet.dto.WalletSummaryResponse;
import com.splitpay.budget.wallet.entity.Direction;
import com.splitpay.budget.wallet.entity.TransactionType;
import com.splitpay.budget.wallet.entity.Wallet;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.messaging.EventPublisher;
import com.splitpay.budget.wallet.messaging.WalletEventTypes;
import com.splitpay.budget.wallet.messaging.payload.PaymentFailedPayload;
import com.splitpay.budget.wallet.messaging.payload.WalletCreatedPayload;
import com.splitpay.budget.wallet.messaging.payload.WalletMovementPayload;
import com.splitpay.budget.wallet.repository.WalletRepository;
import com.splitpay.budget.wallet.repository.WalletTransactionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place where a balance changes. Every movement locks the wallet row, writes one immutable
 * transaction and announces it ({@code wallet.credited} / {@code wallet.debited}) after the commit.
 * Two wallets are always locked in the order of their user ids, so two opposite transfers cannot deadlock.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class WalletService {

    private static final int MAX_TITLE = 255;

    private final WalletRepository wallets;
    private final WalletTransactionRepository transactions;
    private final EventPublisher events;
    private final WalletProperties properties;

    /** State an expense should have in the wallet. {@code payerId} and {@code amount} are null once deleted. */
    public record ExpenseCharge(String expenseId, UUID payerId, BigDecimal amount, String title,
                                boolean recurring, boolean paidFromWallet) {
    }

    // ---------------------------------------------------------------- read

    /** Opens the wallet on first use: accounts created before this service have none yet. */
    public Wallet getOrCreate(UUID userId) {
        return wallets.findByUserId(userId).orElseGet(() -> {
            create(userId);
            return wallets.findByUserId(userId).orElseThrow();
        });
    }

    public WalletSummaryResponse summary(UUID userId) {
        Wallet wallet = getOrCreate(userId);
        Instant monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
        BigDecimal in = transactions.sumSince(wallet.getId(), Direction.IN, monthStart);
        BigDecimal out = transactions.sumSince(wallet.getId(), Direction.OUT, monthStart);
        return new WalletSummaryResponse(wallet.getId(), wallet.getBalance(), wallet.getCurrency(), in, out,
                in.subtract(out), transactions.countByWalletId(wallet.getId()));
    }

    public PageResponse<TransactionResponse> history(UUID userId, Direction direction, TransactionType type,
                                                     int page, int size) {
        UUID walletId = getOrCreate(userId).getId();
        Specification<WalletTransaction> filter = (root, query, cb) -> cb.equal(root.get("walletId"), walletId);
        if (direction != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("direction"), direction));
        }
        if (type != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.of(transactions.findAll(filter, pageable), TransactionResponse::of);
    }

    // ---------------------------------------------------------------- user actions

    /** Simulated payment: no bank is contacted, the amount is simply added. */
    public void topUp(UUID userId, BigDecimal amount, String idempotencyKey) {
        Wallet wallet = lock(userId);
        Movement movement = new Movement(Direction.IN, TransactionType.TOP_UP, amount, "Wallet top up")
                .key(prefixed("TOP_UP", idempotencyKey));
        if (replayed(wallet, movement).isEmpty()) {
            post(wallet, movement);
        }
    }

    public void transferToMember(UUID fromUserId, String fromName, UUID toUserId, String toName,
                                 BigDecimal amount, String note, String idempotencyKey) {
        if (fromUserId.equals(toUserId)) {
            throw new ApiException(ErrorCode.SELF_TRANSFER, "You cannot send money to yourself.");
        }
        Map<UUID, Wallet> locked = lockAll(List.of(fromUserId, toUserId));
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        Movement out = new Movement(Direction.OUT, TransactionType.TRANSFER, amount, "Transfer to " + toName)
                .key(prefixed("TRANSFER", idempotencyKey)).note(cleanNote).counterparty(toUserId);
        if (replayed(locked.get(fromUserId), out).isPresent()) {
            return;
        }
        post(locked.get(fromUserId), out);
        post(locked.get(toUserId), new Movement(Direction.IN, TransactionType.TRANSFER, amount,
                "Transfer from " + fromName).note(cleanNote).counterparty(fromUserId));
    }

    // ---------------------------------------------------------------- other services

    /** Debt repayment. Calling it again with the same key returns the first transaction. */
    public WalletTransaction repay(UUID debtorId, UUID creditorId, BigDecimal amount, String currency,
                                   String reference, String idempotencyKey) {
        if (debtorId.equals(creditorId)) {
            throw new ApiException(ErrorCode.SELF_TRANSFER, "You cannot repay yourself.");
        }
        if (currency != null && !currency.equalsIgnoreCase(properties.currency())) {
            throw new ApiException(ErrorCode.CURRENCY_MISMATCH,
                    "The wallet only holds " + properties.currency() + ".");
        }
        Map<UUID, Wallet> locked = lockAll(List.of(debtorId, creditorId));
        Movement out = new Movement(Direction.OUT, TransactionType.REPAYMENT, amount, "Debt repayment")
                .key(prefixed("REPAYMENT", idempotencyKey)).counterparty(creditorId).reference(reference);
        Optional<WalletTransaction> previous = replayed(locked.get(debtorId), out);
        if (previous.isPresent()) {
            return previous.get();
        }
        WalletTransaction paid = post(locked.get(debtorId), out);
        post(locked.get(creditorId), new Movement(Direction.IN, TransactionType.REPAYMENT, amount,
                "Debt repayment received").counterparty(debtorId).reference(reference));
        return paid;
    }

    /** Takes a savings contribution. The contribution id is the key: it can only be paid once. */
    public WalletTransaction debitSavings(UUID userId, UUID contributionId, UUID goalId, String goalName,
                                          BigDecimal amount) {
        Wallet wallet = lock(userId);
        Movement movement = new Movement(Direction.OUT, TransactionType.SAVINGS, amount,
                goalName == null || goalName.isBlank() ? "Savings goal" : goalName)
                .key(contributionKey(contributionId)).reference("GOAL-" + goalId);
        return replayed(wallet, movement).orElseGet(() -> post(wallet, movement));
    }

    /** Gives contributions back, once each. One that was never taken from the wallet is skipped. */
    public void refundSavings(UUID userId, List<UUID> contributionIds) {
        Wallet wallet = lock(userId);
        for (UUID contributionId : contributionIds) {
            String key = contributionKey(contributionId);
            transactions.findByWalletIdAndIdempotencyKey(wallet.getId(), key).ifPresent(paid -> {
                Movement refund = new Movement(Direction.IN, TransactionType.REFUND, paid.getAmount(),
                        "Refund: " + paid.getTitle()).key("REFUND:" + key).reference(paid.getReference());
                if (replayed(wallet, refund).isEmpty()) {
                    post(wallet, refund);
                }
            });
        }
    }

    /**
     * Brings the wallet to the state of the expense: charges the payer, then only moves the difference when
     * the amount changes, and refunds whoever should no longer pay (deleted expense, other payer, option
     * removed). When the balance is too low nothing is taken and the payer is told.
     */
    public void syncExpense(ExpenseCharge charge) {
        String reference = "EXPENSE-" + charge.expenseId();
        TreeSet<UUID> users = new TreeSet<>();
        transactions.findByReference(reference).forEach(transaction -> users.add(transaction.getUserId()));
        if (charge.paidFromWallet()) {
            users.add(charge.payerId());
        }
        if (users.isEmpty()) {
            return;
        }
        Map<UUID, Wallet> locked = lockAll(List.copyOf(users));

        // Read again now that the wallets are locked.
        Map<UUID, BigDecimal> charged = new HashMap<>();
        for (WalletTransaction transaction : transactions.findByReference(reference)) {
            BigDecimal signed = transaction.getDirection() == Direction.OUT
                    ? transaction.getAmount() : transaction.getAmount().negate();
            charged.merge(transaction.getUserId(), signed, BigDecimal::add);
        }

        TransactionType type = charge.recurring() ? TransactionType.RECURRING : TransactionType.EXPENSE;
        for (UUID userId : users) {
            BigDecimal target = charge.paidFromWallet() && userId.equals(charge.payerId())
                    ? charge.amount() : BigDecimal.ZERO;
            BigDecimal difference = target.subtract(charged.getOrDefault(userId, BigDecimal.ZERO));
            Wallet wallet = locked.get(userId);
            if (difference.signum() < 0) {
                post(wallet, new Movement(Direction.IN, TransactionType.REFUND, difference.negate(),
                        "Refund: " + charge.title()).reference(reference));
            } else if (difference.signum() > 0) {
                if (wallet.getBalance().compareTo(difference) < 0) {
                    log.info("Balance too low to pay {}", reference);
                    events.publish(WalletEventTypes.WALLET_PAYMENT_FAILED, new PaymentFailedPayload(userId, difference,
                            wallet.getBalance(), wallet.getCurrency(), charge.title(), reference));
                } else {
                    post(wallet, new Movement(Direction.OUT, type, difference, charge.title())
                            .reference(reference));
                }
            }
        }
    }

    // ---------------------------------------------------------------- core

    private WalletTransaction post(Wallet wallet, Movement movement) {
        BigDecimal balance = movement.direction == Direction.IN
                ? wallet.getBalance().add(movement.amount)
                : wallet.getBalance().subtract(movement.amount);
        if (balance.signum() < 0) {
            throw new ApiException(ErrorCode.INSUFFICIENT_FUNDS,
                    "Your wallet balance is too low: " + wallet.getBalance().toPlainString() + " "
                            + wallet.getCurrency() + " available.");
        }
        wallet.setBalance(balance);
        WalletTransaction saved = transactions.save(WalletTransaction.builder()
                .walletId(wallet.getId())
                .userId(wallet.getUserId())
                .direction(movement.direction)
                .type(movement.type)
                .amount(movement.amount)
                .balanceAfter(balance)
                .currency(wallet.getCurrency())
                .title(movement.title)
                .note(movement.note)
                .counterpartyId(movement.counterpartyId)
                .reference(movement.reference)
                .idempotencyKey(movement.key)
                .createdAt(Instant.now())
                .build());
        events.publish(movement.direction == Direction.IN ? WalletEventTypes.WALLET_CREDITED : WalletEventTypes.WALLET_DEBITED,
                WalletMovementPayload.of(saved));
        return saved;
    }

    /** The movement already stored under this key, if any; the same key with another amount is refused. */
    private Optional<WalletTransaction> replayed(Wallet wallet, Movement movement) {
        if (movement.key == null) {
            return Optional.empty();
        }
        Optional<WalletTransaction> previous =
                transactions.findByWalletIdAndIdempotencyKey(wallet.getId(), movement.key);
        previous.ifPresent(transaction -> {
            if (transaction.getAmount().compareTo(movement.amount) != 0) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_CONFLICT,
                        "This operation was already done with a different amount.");
            }
        });
        return previous;
    }

    private Map<UUID, Wallet> lockAll(List<UUID> userIds) {
        Map<UUID, Wallet> locked = new HashMap<>();
        new TreeSet<>(userIds).forEach(userId -> locked.put(userId, lock(userId)));
        return locked;
    }

    private Wallet lock(UUID userId) {
        return wallets.findByUserIdForUpdate(userId).orElseGet(() -> {
            create(userId);
            return wallets.findByUserIdForUpdate(userId).orElseThrow();
        });
    }

    private void create(UUID userId) {
        UUID walletId = UUID.randomUUID();
        if (wallets.createIfAbsent(walletId, userId, properties.currency()) == 1) {
            events.publish(WalletEventTypes.WALLET_CREATED,
                    new WalletCreatedPayload(userId, walletId, properties.currency()));
        }
    }

    private static String contributionKey(UUID contributionId) {
        return "CONTRIBUTION:" + contributionId;
    }

    private static String prefixed(String prefix, String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        if (key.length() > 80) {
            throw new ApiException(ErrorCode.INVALID_ARGUMENT, "The idempotency key is limited to 80 characters.");
        }
        return prefix + ":" + key.trim();
    }

    /** Description of a movement before it is posted. */
    private static final class Movement {
        private final Direction direction;
        private final TransactionType type;
        private final BigDecimal amount;
        private final String title;
        private String key;
        private String note;
        private UUID counterpartyId;
        private String reference;

        private Movement(Direction direction, TransactionType type, BigDecimal amount, String title) {
            this.direction = direction;
            this.type = type;
            this.amount = amount;
            this.title = title.length() > MAX_TITLE ? title.substring(0, MAX_TITLE) : title;
        }

        private Movement key(String value) {
            this.key = value;
            return this;
        }

        private Movement note(String value) {
            this.note = value;
            return this;
        }

        private Movement counterparty(UUID value) {
            this.counterpartyId = value;
            return this;
        }

        private Movement reference(String value) {
            this.reference = value;
            return this;
        }
    }
}
