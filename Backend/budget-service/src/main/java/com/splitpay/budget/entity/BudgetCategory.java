package com.splitpay.budget.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Categorie de depenses d'un budget et plafond qui lui est attribue.
 * {@code spentAmount} est un cumul tenu a jour par les evenements
 * {@code expense.created} / {@code expense.cancelled} : le detail des depenses
 * reste la propriete de l'expense-service.
 */
@Entity
@Table(name = "budget_categories")
@Getter
@Setter
@NoArgsConstructor
public class BudgetCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "budget_id", nullable = false, updatable = false)
    private Budget budget;

    @Column(name = "category_name", nullable = false, length = 100)
    private String categoryName;

    @Column(name = "allocated_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal allocatedAmount;

    @Column(name = "spent_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal spentAmount = BigDecimal.ZERO;

    @Column(name = "description")
    private String description;

    /** Vrai une fois l'evenement budget.threshold-reached emis (evite les doublons d'alerte). */
    @Column(name = "threshold_notified", nullable = false)
    private boolean thresholdNotified;

    public BigDecimal remaining() {
        return allocatedAmount.subtract(spentAmount);
    }

    /** Pourcentage du plafond consomme, arrondi a 2 decimales. */
    public BigDecimal usagePercent() {
        if (allocatedAmount.signum() == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return spentAmount.multiply(BigDecimal.valueOf(100))
                .divide(allocatedAmount, 2, RoundingMode.HALF_UP);
    }

    public boolean isOverBudget() {
        return spentAmount.compareTo(allocatedAmount) > 0;
    }
}
