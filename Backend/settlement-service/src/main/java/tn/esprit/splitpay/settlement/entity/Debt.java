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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "debt",
        uniqueConstraints = @UniqueConstraint(name = "uq_debt_expense",
                columnNames = {"expense_id", "debtor_id", "creditor_id"}),
        indexes = {
                @Index(name = "idx_debt_group", columnList = "group_id"),
                @Index(name = "idx_debt_debtor", columnList = "debtor_id, status"),
                @Index(name = "idx_debt_creditor", columnList = "creditor_id, status"),
                @Index(name = "idx_debt_due", columnList = "status, due_date")
        })
@Check(name = "chk_debt_amounts",
        constraints = "original_amount > 0 AND remaining_amount >= 0 AND remaining_amount <= original_amount")
@Check(name = "chk_debt_parties", constraints = "creditor_id <> debtor_id")
@Getter
@Setter
@NoArgsConstructor
public class Debt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "expense_id", length = 64)
    private String expenseId;

    @Column(name = "creditor_id", nullable = false)
    private UUID creditorId;

    @Column(name = "debtor_id", nullable = false)
    private UUID debtorId;

    @Column(name = "original_amount", nullable = false, precision = 12, scale = 3)
    private BigDecimal originalAmount;

    @Column(name = "remaining_amount", nullable = false, precision = 12, scale = 3)
    private BigDecimal remainingAmount;

    @Column(nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String currency = "TND";

    @Column(length = 255)
    private String description;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)   // VARCHAR(20) as in the spec, not a MariaDB ENUM
    @Column(nullable = false, length = 20)
    private DebtStatus status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @OneToMany(mappedBy = "debt", fetch = FetchType.LAZY)
    private List<Repayment> repayments = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (currency == null) {
            currency = "TND";
        }
    }

    public boolean isManual() {
        return expenseId == null;
    }
}
