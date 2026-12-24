package tn.esprit.splitpay.recurring.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecurringOccurrenceRepository extends JpaRepository<RecurringOccurrence, UUID> {
    Optional<RecurringOccurrence> findByRecurringExpenseIdAndScheduledDate(UUID recurringExpenseId, LocalDate scheduledDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RecurringOccurrence o where o.id = :id")
    Optional<RecurringOccurrence> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select o from RecurringOccurrence o, RecurringExpense r
            where o.recurringExpenseId = r.id and r.payerId = :payerId
              and (:status is null or o.status = :status)
            """)
    Page<RecurringOccurrence> findAllByPayerIdAndOptionalStatus(
            @Param("payerId") UUID payerId,
            @Param("status") OccurrenceStatus status,
            Pageable pageable);

    @Query("""
            select o from RecurringOccurrence o, RecurringExpense r
            where o.recurringExpenseId = r.id and o.id = :id and r.payerId = :payerId
            """)
    Optional<RecurringOccurrence> findByIdAndPayerId(@Param("id") UUID id, @Param("payerId") UUID payerId);

    Page<RecurringOccurrence> findAllByRecurringExpenseIdOrderByScheduledDateAsc(
            UUID recurringExpenseId, Pageable pageable);

    List<RecurringOccurrence> findAllByExpenseId(String expenseId);

    List<RecurringOccurrence> findAllByRecurringExpenseIdAndStatusIn(
            UUID recurringExpenseId, List<OccurrenceStatus> statuses);

    @Modifying(flushAutomatically = true)
    @Query("delete from RecurringOccurrence o where o.recurringExpenseId = :recurringExpenseId")
    int deleteAllByRecurringExpenseId(@Param("recurringExpenseId") UUID recurringExpenseId);
}
