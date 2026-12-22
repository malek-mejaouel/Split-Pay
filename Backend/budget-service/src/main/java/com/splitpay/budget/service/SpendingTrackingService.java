package com.splitpay.budget.service;

import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetCategory;
import com.splitpay.budget.repository.BudgetCategoryRepository;
import com.splitpay.budget.repository.BudgetRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Met a jour le cumul depense par categorie a partir des evenements de l'expense-service.
 * Appele par le consommateur RabbitMQ : aucun utilisateur n'est authentifie ici.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpendingTrackingService {

    private final BudgetRepository budgetRepository;
    private final BudgetCategoryRepository categoryRepository;
    private final ThresholdNotifier thresholdNotifier;

    /** expense.created : ajoute {@code amount} au cumul de la categorie. */
    @Transactional
    public void recordExpense(UUID groupId, String categoryName, BigDecimal amount, LocalDate date) {
        apply(groupId, categoryName, amount, date, +1);
    }

    /** expense.cancelled : retire {@code amount} du cumul (jamais sous zero). */
    @Transactional
    public void reverseExpense(UUID groupId, String categoryName, BigDecimal amount, LocalDate date) {
        apply(groupId, categoryName, amount, date, -1);
    }

    private void apply(UUID groupId, String categoryName, BigDecimal amount, LocalDate date, int sign) {
        Optional<Budget> budget = budgetRepository.findActiveCovering(groupId, date);
        if (budget.isEmpty()) {
            log.debug("No active budget for group {} on {}, expense ignored", groupId, date);
            return;
        }
        Optional<BudgetCategory> found = categoryRepository.findForUpdate(budget.get().getId(), categoryName);
        if (found.isEmpty()) {
            log.debug("Category '{}' not in budget {}, expense ignored", categoryName, budget.get().getId());
            return;
        }

        BudgetCategory category = found.get();
        BigDecimal delta = amount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal updated = sign > 0
                ? category.getSpentAmount().add(delta)
                : category.getSpentAmount().subtract(delta).max(BigDecimal.ZERO.setScale(2));
        category.setSpentAmount(updated);
        thresholdNotifier.evaluate(budget.get(), category);
    }
}
