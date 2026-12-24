package tn.esprit.splitpay.recurring.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "recurring_occurrences", uniqueConstraints = {
        @UniqueConstraint(name = "uk_recurring_occurrence_date",
                columnNames = {"recurring_expense_id", "scheduled_date"})
})
@Getter
@Setter
public class RecurringOccurrence {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Reference de la regle recurrente (cle etrangere logique vers recurring_expenses.id). */
    @Column(name = "recurring_expense_id", nullable = false)
    private UUID recurringExpenseId;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OccurrenceStatus status = OccurrenceStatus.PLANNED;

    private String expenseId;

    @Column(length = 500)
    private String observations;

    private Instant notifiedAt;

    private Instant triggeredAt;
}
