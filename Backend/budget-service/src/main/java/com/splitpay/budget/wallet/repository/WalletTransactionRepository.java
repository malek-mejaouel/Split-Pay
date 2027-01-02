package com.splitpay.budget.wallet.repository;

import com.splitpay.budget.wallet.entity.Direction;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletTransactionRepository
        extends JpaRepository<WalletTransaction, UUID>, JpaSpecificationExecutor<WalletTransaction> {

    Optional<WalletTransaction> findByWalletIdAndIdempotencyKey(UUID walletId, String idempotencyKey);

    List<WalletTransaction> findByReference(String reference);

    long countByWalletId(UUID walletId);

    @Query("""
            select coalesce(sum(t.amount), 0)
            from WalletTransaction t
            where t.walletId = :walletId and t.direction = :direction and t.createdAt >= :since
            """)
    BigDecimal sumSince(@Param("walletId") UUID walletId, @Param("direction") Direction direction,
                        @Param("since") Instant since);
}
