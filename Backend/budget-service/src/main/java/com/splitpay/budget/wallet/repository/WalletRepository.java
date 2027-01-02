package com.splitpay.budget.wallet.repository;

import com.splitpay.budget.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUserId(UUID userId);

    /** Row lock: two movements of the same wallet never read the same balance. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.userId = :userId")
    Optional<Wallet> findByUserIdForUpdate(@Param("userId") UUID userId);

    /** @return 1 when the wallet was created, 0 when the user already had one. */
    @Modifying
    @Query(value = """
            INSERT INTO wallets (id, user_id, balance, currency, created_at)
            VALUES (:id, :userId, 0, :currency, now())
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    int createIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId, @Param("currency") String currency);
}
