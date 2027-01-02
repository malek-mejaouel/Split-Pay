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
        applyDelta(groupId, categoryName, amount, date);
    }

    /** expense.cancelled : retire {@code amount} du cumul (jamais sous zero). */
    @Transactional
    public void reverseExpense(UUID groupId, String categoryName, BigDecimal amount, LocalDate date) {
        applyDelta(groupId, categoryName, amount.negate(), date);
    }

    /**
     * expense.updated : dans la meme categorie du meme budget, seule la difference est appliquee, pour
     * ne pas repasser sous le seuil d'alerte puis renvoyer une notification deja envoyee.
     */
    @Transactional
    public void replaceExpense(UUID groupId, Spending previous, Spending current) {
        boolean sameCategory = previous.category().equalsIgnoreCase(current.category());
        if (sameCategory && budgetId(groupId, previous.date()).equals(budgetId(groupId, current.date()))) {
            applyDelta(groupId, current.category(), current.amount().subtract(previous.amount()), current.date());
        } else {
            reverseExpense(groupId, previous.category(), previous.amount(), previous.date());
            recordExpense(groupId, current.category(), current.amount(), current.date());
        }
    }

    private Optional<UUID> budgetId(UUID groupId, LocalDate date) {
        return budgetRepository.findActiveCovering(groupId, date).map(Budget::getId);
    }

    private void applyDelta(UUID groupId, String categoryName, BigDecimal delta, LocalDate date) {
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
        category.setSpentAmount(category.getSpentAmount()
                .add(delta.setScale(2, RoundingMode.HALF_UP))
                .max(BigDecimal.ZERO.setScale(2)));
        thresholdNotifier.evaluate(budget.get(), category);
    }

    /** Ce qu'une depense consomme dans un budget. */
    public record Spending(String category, BigDecimal amount, LocalDate date) {
    }
}
