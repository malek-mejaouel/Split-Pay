package com.splitpay.budget.wallet.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** One line of the wallet activity. Never updated nor deleted: a correction is a new line. */
@Entity
@Immutable
@Table(name = "wallet_transactions")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 3)
    private Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private TransactionType type;

    /** Always positive: {@link #direction} carries the sign. */
    @Column(name = "amount", nullable = false, precision = 19, scale = 3)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 3)
    private BigDecimal balanceAfter;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "note", length = 255)
    private String note;

    /** The other user of a transfer or a repayment. */
    @Column(name = "counterparty_id")
    private UUID counterpartyId;

    /** What this movement pays: {@code REPAYMENT-12}, {@code EXPENSE-7}, {@code GOAL-<uuid>}. */
    @Column(name = "reference", length = 100)
    private String reference;

    /** Unique per wallet: the same request sent twice moves the money once. */
    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
