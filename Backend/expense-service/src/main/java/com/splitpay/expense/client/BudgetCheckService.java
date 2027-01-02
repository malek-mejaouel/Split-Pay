package com.splitpay.expense.client;

import com.splitpay.expense.dto.BudgetCheck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Compare une nouvelle depense au budget du groupe. Le resultat est informatif : un depassement ou une panne
 * de Budget Service n'empeche jamais d'enregistrer la depense.
 */
@Service
public class BudgetCheckService {

    private static final Logger log = LoggerFactory.getLogger(BudgetCheckService.class);

    private final BudgetClient budgetClient;

    public BudgetCheckService(BudgetClient budgetClient) {
        this.budgetClient = budgetClient;
    }

    /** @return {@code null} si aucun budget ne couvre cette depense, ou si Budget Service est indisponible. */
    public BudgetCheck check(UUID groupId, String category, LocalDate date, BigDecimal amount) {
        try {
            BudgetClient.Availability a = budgetClient.availability(groupId, category, date, amount);
            if (a == null || !a.budgetDefined()) {
                return null;
            }
            return new BudgetCheck(a.allocatedAmount(), a.availableAmount(), Boolean.TRUE.equals(a.withinCeiling()));
        } catch (RuntimeException e) {
            log.warn("Budget Service indisponible, depense enregistree sans controle du budget : {}", e.getMessage());
            return null;
        }
    }
}
