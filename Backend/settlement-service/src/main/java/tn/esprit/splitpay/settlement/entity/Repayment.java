package tn.esprit.splitpay.settlement.entity;

import java.util.UUID;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "repayment",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_repayment_idem", columnNames = "idempotency_key"),
                @UniqueConstraint(name = "uq_repayment_tx", columnNames = "transaction_id")
        },
        indexes = @Index(name = "idx_repayment_debt", columnList = "debt_id, status"))
@Check(name = "chk_repayment_amount", constraints = "amount > 0")
@Getter
@Setter
@NoArgsConstructor
public class Repayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "debt_id", nullable = false, foreignKey = @ForeignKey(name = "fk_repayment_debt"))
    private Debt debt;

    @Column(name = "payer_id", nullable = false)
    private UUID payerId;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal amount;

    @Column(name = "payment_date", nullable = false)
    private LocalDateTime paymentDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)   // VARCHAR(20) as in the spec, not a MariaDB ENUM
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "transaction_id", length = 64)
    private String transactionId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)   // VARCHAR(20) as in the spec, not a MariaDB ENUM
    @Column(nullable = false, length = 20)
    private RepaymentStatus status;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (paymentDate == null) {
            paymentDate = createdAt;
        }
    }

    /** Reference sent to Wallet; the Wallet events carry it back. */
    public String walletReference() {
        return "REPAYMENT-" + id;
    }
}
