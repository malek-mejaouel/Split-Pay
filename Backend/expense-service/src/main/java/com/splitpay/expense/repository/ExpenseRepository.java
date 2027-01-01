package com.splitpay.expense.repository;

import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.dto.CategoryStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, Long>, JpaSpecificationExecutor<Expense> {

    List<Expense> findByGroupId(UUID groupId);

    long countByGroupId(UUID groupId);

    /** Total des depenses d'un groupe (null s'il n'y en a aucune). */
    @Query("select sum(e.amount) from Expense e where e.groupId = :groupId")
    BigDecimal sumAmountByGroup(@Param("groupId") UUID groupId);

    /** Agregation par categorie. */
    @Query("select new com.splitpay.expense.dto.CategoryStat(e.category, sum(e.amount), count(e)) "
            + "from Expense e where e.groupId = :groupId group by e.category order by sum(e.amount) desc")
    List<CategoryStat> statsByCategory(@Param("groupId") UUID groupId);
}
