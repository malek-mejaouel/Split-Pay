package com.splitpay.budget.repository;

import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    List<Budget> findByGroupIdOrderByStartDateDesc(UUID groupId);

    List<Budget> findByGroupIdAndStatusOrderByStartDateDesc(UUID groupId, BudgetStatus status);

    /** Budget ACTIVE du groupe dont la periode couvre {@code date}. */
    @Query("""
            select b from Budget b
            where b.groupId = :groupId
              and b.status = com.splitpay.budget.entity.BudgetStatus.ACTIVE
              and b.startDate <= :date and b.endDate >= :date
            """)
    Optional<Budget> findActiveCovering(@Param("groupId") UUID groupId, @Param("date") LocalDate date);

    /** Budgets ACTIVE du groupe dont la periode chevauche [start, end], hors {@code excludeId} (passer un UUID nul-sentinelle, jamais null : PostgreSQL ne type pas un parametre null). */
    @Query("""
            select count(b) > 0 from Budget b
            where b.groupId = :groupId
              and b.status = com.splitpay.budget.entity.BudgetStatus.ACTIVE
              and b.id <> :excludeId
              and b.startDate <= :end and b.endDate >= :start
            """)
    boolean existsActiveOverlap(@Param("groupId") UUID groupId,
                                @Param("start") LocalDate start,
                                @Param("end") LocalDate end,
                                @Param("excludeId") UUID excludeId);
}
