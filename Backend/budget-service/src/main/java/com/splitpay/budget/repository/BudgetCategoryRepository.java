package com.splitpay.budget.repository;

import com.splitpay.budget.entity.BudgetCategory;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BudgetCategoryRepository extends JpaRepository<BudgetCategory, UUID> {

    boolean existsByBudget_IdAndCategoryNameIgnoreCase(UUID budgetId, String categoryName);

    boolean existsByBudget_IdAndCategoryNameIgnoreCaseAndIdNot(UUID budgetId, String categoryName, UUID id);

    Optional<BudgetCategory> findByIdAndBudget_Id(UUID id, UUID budgetId);

    Optional<BudgetCategory> findByBudget_IdAndCategoryNameIgnoreCase(UUID budgetId, String categoryName);

    /**
     * Lecture avec verrou ecriture : deux evenements concurrents sur la meme categorie
     * ne doivent pas ecraser mutuellement leur increment de {@code spentAmount}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from BudgetCategory c where c.budget.id = :budgetId and lower(c.categoryName) = lower(:name)")
    Optional<BudgetCategory> findForUpdate(@Param("budgetId") UUID budgetId, @Param("name") String name);
}
