package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.splitpay.user.entity.ProcessedEvent;

import java.util.UUID;

/** Idempotency store for consumed RabbitMQ events. */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
