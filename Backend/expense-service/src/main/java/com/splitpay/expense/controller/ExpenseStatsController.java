package com.splitpay.expense.controller;

import com.splitpay.expense.dto.CategoryStat;
import com.splitpay.expense.dto.GroupSummary;
import com.splitpay.expense.dto.MonthlyStat;
import com.splitpay.expense.service.ExpenseStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses/stats")
@Tag(name = "Statistics", description = "Statistiques des depenses d'un groupe")
public class ExpenseStatsController {

    private final ExpenseStatsService statsService;

    public ExpenseStatsController(ExpenseStatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Total, nombre et moyenne des depenses d'un groupe")
    public GroupSummary summary(@RequestParam UUID groupId) {
        return statsService.summary(groupId);
    }

    @GetMapping("/by-category")
    @Operation(summary = "Depenses d'un groupe par categorie")
    public List<CategoryStat> byCategory(@RequestParam UUID groupId) {
        return statsService.byCategory(groupId);
    }

    @GetMapping("/monthly")
    @Operation(summary = "Depenses mensuelles d'un groupe")
    public List<MonthlyStat> monthly(@RequestParam UUID groupId) {
        return statsService.monthly(groupId);
    }
}
