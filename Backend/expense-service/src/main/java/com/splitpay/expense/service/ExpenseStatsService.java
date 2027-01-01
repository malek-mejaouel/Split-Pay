package com.splitpay.expense.service;

import com.splitpay.expense.client.GroupMembershipService;
import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.dto.CategoryStat;
import com.splitpay.expense.dto.GroupSummary;
import com.splitpay.expense.dto.MonthlyStat;
import com.splitpay.expense.repository.ExpenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Statistiques calculees par requetes et agregations (aucune entite supplementaire). */
@Service
@Transactional(readOnly = true)
public class ExpenseStatsService {

    private final ExpenseRepository expenseRepository;
    private final GroupMembershipService groupMembership;

    public ExpenseStatsService(ExpenseRepository expenseRepository, GroupMembershipService groupMembership) {
        this.expenseRepository = expenseRepository;
        this.groupMembership = groupMembership;
    }

    /** Total, nombre et moyenne des depenses d'un groupe. */
    public GroupSummary summary(UUID groupId) {
        groupMembership.assertCallerIsMember(groupId);
        long count = expenseRepository.countByGroupId(groupId);
        BigDecimal total = expenseRepository.sumAmountByGroup(groupId);
        if (total == null) {
            total = BigDecimal.ZERO;
        }
        total = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal average = count == 0
                ? BigDecimal.ZERO.setScale(2)
                : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        return new GroupSummary(groupId, count, total, average);
    }

    /** Depenses par categorie (requete JPQL avec GROUP BY). */
    public List<CategoryStat> byCategory(UUID groupId) {
        groupMembership.assertCallerIsMember(groupId);
        return expenseRepository.statsByCategory(groupId);
    }

    /** Depenses mensuelles, du mois le plus ancien au plus recent. */
    public List<MonthlyStat> monthly(UUID groupId) {
        groupMembership.assertCallerIsMember(groupId);
        Map<YearMonth, BigDecimal> totals = new TreeMap<>();
        Map<YearMonth, Long> counts = new TreeMap<>();
        for (Expense e : expenseRepository.findByGroupId(groupId)) {
            YearMonth month = YearMonth.from(e.getExpenseDate());
            totals.merge(month, e.getAmount(), BigDecimal::add);
            counts.merge(month, 1L, Long::sum);
        }
        List<MonthlyStat> result = new ArrayList<>();
        totals.forEach((month, total) -> result.add(new MonthlyStat(month.toString(), total, counts.get(month))));
        return result;
    }
}
