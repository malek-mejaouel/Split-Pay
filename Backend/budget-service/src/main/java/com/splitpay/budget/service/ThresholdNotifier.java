package com.splitpay.budget.service;

import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetCategory;
import com.splitpay.budget.messaging.EventPublisher;
import com.splitpay.budget.messaging.EventTypes;
import com.splitpay.budget.messaging.payload.BudgetThresholdReachedPayload;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Decide quand publier {@code budget.threshold-reached}. L'alerte part une seule
 * fois lorsque la categorie franchit son seuil ; elle est rearmee si la categorie
 * repasse sous le seuil (annulation de depense, plafond releve).
 */
@Component
@RequiredArgsConstructor
public class ThresholdNotifier {

    private final EventPublisher eventPublisher;

    /** A appeler dans une transaction, apres toute modification du depense ou du plafond. */
    public void evaluate(Budget budget, BudgetCategory category) {
        boolean reached = isReached(budget, category);
        if (reached && !category.isThresholdNotified()) {
            category.setThresholdNotified(true);
            eventPublisher.publish(EventTypes.BUDGET_THRESHOLD_REACHED, new BudgetThresholdReachedPayload(
                    budget.getId(),
                    budget.getGroupId(),
                    budget.getCreatedBy(),
                    budget.getName(),
                    category.getCategoryName(),
                    category.getAllocatedAmount(),
                    category.getSpentAmount(),
                    category.usagePercent(),
                    budget.getAlertThresholdPercent()));
        } else if (!reached && category.isThresholdNotified()) {
            category.setThresholdNotified(false);
        }
    }

    private static boolean isReached(Budget budget, BudgetCategory category) {
        if (category.getAllocatedAmount().signum() <= 0) {
            return false;
        }
        // spent * 100 >= allocated * threshold  (evite toute division)
        BigDecimal left = category.getSpentAmount().multiply(BigDecimal.valueOf(100));
        BigDecimal right = category.getAllocatedAmount().multiply(BigDecimal.valueOf(budget.getAlertThresholdPercent()));
        return left.compareTo(right) >= 0;
    }
}
