package com.splitpay.budget.wallet.repository;

import com.splitpay.budget.wallet.entity.WalletProcessedEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Stockage d'idempotence des evenements RabbitMQ consommes. */
@Repository
public interface WalletProcessedEventRepository extends JpaRepository<WalletProcessedEvent, UUID> {
}
