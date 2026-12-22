package tn.esprit.splitpay.recurring.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.enums.Frequency;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, UUID> {
    Page<RecurringExpense> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate date, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurringExpense r where r.id = :id")
    java.util.Optional<RecurringExpense> findByIdForUpdate(@Param("id") UUID id);

    Page<RecurringExpense> findByGroupId(UUID groupId, Pageable pageable);

    boolean existsByGroupIdAndTitleIgnoreCaseAndFrequencyAndActiveTrue(UUID groupId, String title, Frequency frequency);

    List<RecurringExpense> findAllByGroupIdAndTitleIgnoreCaseAndFrequencyAndActiveTrue(
            UUID groupId, String title, Frequency frequency);
}
