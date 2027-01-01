package tn.esprit.splitpay.settlement.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.splitpay.settlement.messaging.events.*;

/**
 * Sends to RabbitMQ only AFTER the database transaction committed, so Notification never
 * announces a payment that was rolled back. (Remaining gap, broker down after commit: Outbox pattern.)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(DebtPartiallyPaidEvent e) {
        send(RabbitConfig.RK_DEBT_PARTIALLY_PAID, EventEnvelope.of("DebtPartiallyPaid", e.payload()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(DebtSettledEvent e) {
        send(RabbitConfig.RK_DEBT_SETTLED, EventEnvelope.of("DebtSettled", e.payload()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(DebtOverdueEvent e) {
        send(RabbitConfig.RK_DEBT_OVERDUE, EventEnvelope.of("DebtOverdue", e.payload()));
    }

    private void send(String routingKey, EventEnvelope<?> envelope) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.SETTLEMENT_EX, routingKey, envelope);
            log.info("Published {} {} with key {}", envelope.eventType(), envelope.eventId(), routingKey);
        } catch (AmqpException ex) {
            // DB already committed: log it. Closed in production by the Outbox pattern.
            log.error("Could not publish {} ({}): {}", envelope.eventType(), routingKey, ex.getMessage());
        }
    }
}
