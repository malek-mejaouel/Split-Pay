package tn.esprit.splitpay.settlement.repository;

import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.DebtStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DebtRepository extends JpaRepository<Debt, Long> {

    List<Debt> findByGroupIdAndDebtorId(UUID groupId, UUID debtorId);

    List<Debt> findByGroupIdAndCreditorId(UUID groupId, UUID creditorId);

    boolean existsByExpenseId(String expenseId);

    List<Debt> findByStatusInAndDueDateBefore(List<DebtStatus> statuses, LocalDate date);

    /**
     * Loads the debt and bumps its @Version at commit, even if no column changes.
     * Used when adding/modifying a repayment so two concurrent repayments on the
     * same debt cannot both pass the "amount <= payable" check.
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select d from Debt d where d.id = :id")
    Optional<Debt> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select d from Debt d
            where ((:asDebtor = true and d.debtorId = :userId) or (:asCreditor = true and d.creditorId = :userId))
              and (:groupId is null or d.groupId = :groupId)
              and (:status is null or d.status = :status)
            order by d.createdAt desc
            """)
    List<Debt> search(@Param("userId") UUID userId,
                      @Param("asDebtor") boolean asDebtor,
                      @Param("asCreditor") boolean asCreditor,
                      @Param("groupId") UUID groupId,
                      @Param("status") DebtStatus status);

    @Query("""
            select coalesce(sum(d.remainingAmount), 0) from Debt d
            where d.groupId = :groupId and d.debtorId = :userId and d.status in :statuses
            """)
    BigDecimal sumOwedBy(@Param("groupId") UUID groupId, @Param("userId") UUID userId,
                         @Param("statuses") Collection<DebtStatus> statuses);

    @Query("""
            select coalesce(sum(d.remainingAmount), 0) from Debt d
            where d.groupId = :groupId and d.creditorId = :userId and d.status in :statuses
            """)
    BigDecimal sumOwedTo(@Param("groupId") UUID groupId, @Param("userId") UUID userId,
                         @Param("statuses") Collection<DebtStatus> statuses);

    // ---------------------------------------------------------------- Phase 11

    List<Debt> findByGroupIdAndStatusIn(UUID groupId, Collection<DebtStatus> statuses);

    /** True if the user is the debtor or the creditor of at least one debt of the group. */
    @Query("""
            select count(d) > 0 from Debt d
            where d.groupId = :groupId and (d.debtorId = :userId or d.creditorId = :userId)
            """)
    boolean isParticipant(@Param("groupId") UUID groupId, @Param("userId") UUID userId);

    /**
     * Reliability score source: per debtor, number of SETTLED debts and how many were settled
     * on or before their due date. Row = [debtorId, settledCount, onTimeCount].
     */
    @Query("""
            select d.debtorId, count(d),
                   sum(case when cast(d.settledAt as LocalDate) <= d.dueDate then 1 else 0 end)
            from Debt d
            where d.groupId = :groupId and d.status = tn.esprit.splitpay.settlement.entity.DebtStatus.SETTLED
            group by d.debtorId
            """)
    List<Object[]> settledStatsByDebtor(@Param("groupId") UUID groupId);
}
