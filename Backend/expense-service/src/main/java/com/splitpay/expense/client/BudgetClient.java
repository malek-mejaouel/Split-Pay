package com.splitpay.expense.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Appel synchrone Expense -> Budget Service (OpenFeign + Eureka, nom Eureka : budget-service) :
 * montant encore disponible dans la categorie du budget actif du groupe.
 * {@code budgetDefined = false} si le groupe n'a pas de budget pour cette categorie.
 */
@FeignClient(name = "${app.budget-service.name:budget-service}")
public interface BudgetClient {

    @GetMapping("/api/budgets/availability")
    Availability availability(@RequestParam("groupId") UUID groupId,
                              @RequestParam("category") String category,
                              @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam("amount") BigDecimal amount);

    record Availability(boolean budgetDefined, BigDecimal allocatedAmount, BigDecimal availableAmount,
                        Boolean withinCeiling) {
    }
}
