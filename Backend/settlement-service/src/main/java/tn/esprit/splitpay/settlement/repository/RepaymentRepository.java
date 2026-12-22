package tn.esprit.splitpay.settlement.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.settlement.entity.Repayment;
import tn.esprit.splitpay.settlement.entity.RepaymentStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RepaymentRepository extends JpaRepository<Repayment, Long> {

    /** Fetches the debt too: this lookup also runs outside a transaction (idempotent replay). */
    @EntityGraph(attributePaths = "debt")
    Optional<Repayment> findByIdempotencyKey(String key);

    Optional<Repayment> findByTransactionId(String transactionId);

    List<Repayment> findByDebtIdOrderByPaymentDateDesc(Long debtId);

    boolean existsByDebtIdAndStatusIn(Long debtId, List<RepaymentStatus> statuses);

    @Query("select coalesce(sum(r.amount), 0) from Repayment r " +
            "where r.debt.id = :debtId and r.status = tn.esprit.splitpay.settlement.entity.RepaymentStatus.PENDING")
    BigDecimal sumPending(@Param("debtId") Long debtId);
}
