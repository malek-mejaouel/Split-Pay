package com.splitpay.savings.repository;

import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.entity.SavingsContribution;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavingsContributionRepository extends JpaRepository<SavingsContribution, UUID> {

    Optional<SavingsContribution> findByIdAndGoalId(UUID id, UUID goalId);

    Page<SavingsContribution> findByGoalId(UUID goalId, Pageable pageable);

    Page<SavingsContribution> findByGoalIdAndStatus(UUID goalId, ContributionStatus status, Pageable pageable);

    List<SavingsContribution> findByGoalIdAndStatus(UUID goalId, ContributionStatus status);

    Page<SavingsContribution> findByStatus(ContributionStatus status, Pageable pageable);

    boolean existsByTransactionId(UUID transactionId);

    boolean existsByTransactionIdAndIdNot(UUID transactionId, UUID id);

    @Query("""
            select coalesce(sum(c.amount), 0)
            from SavingsContribution c
            where c.goalId = :goalId and c.status = :status
            """)
    BigDecimal sumAmountByGoalIdAndStatus(@Param("goalId") UUID goalId,
                                          @Param("status") ContributionStatus status);
}
