package com.splitpay.savings.repository;

import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.SavingsGoal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, UUID> {

    Optional<SavingsGoal> findByIdAndUserId(UUID id, UUID userId);

    Page<SavingsGoal> findByUserId(UUID userId, Pageable pageable);

    Page<SavingsGoal> findByUserIdAndStatus(UUID userId, GoalStatus status, Pageable pageable);

    Page<SavingsGoal> findByUserIdAndStatusNot(UUID userId, GoalStatus status, Pageable pageable);

    long countByUserIdAndStatus(UUID userId, GoalStatus status);

    boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);

    boolean existsByUserIdAndNameIgnoreCaseAndIdNot(UUID userId, String name, UUID id);

    Page<SavingsGoal> findByStatus(GoalStatus status, Pageable pageable);
}
