package tn.esprit.splitpay.settlement.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.exception.BadRequestException;
import tn.esprit.splitpay.settlement.exception.RemoteNotFoundException;
import tn.esprit.splitpay.settlement.exception.ResourceNotFoundException;
import tn.esprit.splitpay.settlement.messaging.events.EventEnvelope;
import tn.esprit.splitpay.settlement.messaging.events.ExpenseSplitConfirmedPayload;
import tn.esprit.splitpay.settlement.messaging.events.WalletTransferPayload;
import tn.esprit.splitpay.settlement.service.DebtService;
import tn.esprit.splitpay.settlement.service.RepaymentService;

/**
 * Consumers. Any other exception (e.g. Expense unavailable) is rethrown so RabbitMQ retries
 * (3 attempts with backoff) and then parks the message in the DLQ. Invalid messages go straight to the DLQ.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementEventListener {

    private final DebtService debtService;
    private final RepaymentService repaymentService;

    @RabbitListener(queues = RabbitConfig.Q_SPLIT)
    public void onExpenseSplitConfirmed(EventEnvelope<ExpenseSplitConfirmedPayload> event) {
        log.info("Received {} {}", event.eventType(), event.eventId());
        if (event.payload() == null || event.payload().expenseId() == null) {
            throw new AmqpRejectAndDontRequeueException("ExpenseSplitConfirmed without expenseId");
        }
        try {
            debtService.createDebtsFromExpense(event.payload());   // Feign call + inserts, idempotent
        } catch (RemoteNotFoundException | BadRequestException e) {
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
    }

    @RabbitListener(queues = RabbitConfig.Q_WALLET)
    public void onWalletTransfer(EventEnvelope<WalletTransferPayload> event) {
        log.info("Received {} {}", event.eventType(), event.eventId());
        if (event.payload() == null || event.eventType() == null) {
            throw new AmqpRejectAndDontRequeueException("Wallet event without payload or eventType");
        }
        try {
            switch (event.eventType()) {
                case "WalletTransferCompleted" -> repaymentService.markCompleted(event.payload());
                case "WalletTransferFailed" -> repaymentService.markFailed(event.payload());
                default -> log.warn("Ignoring unknown wallet event type {}", event.eventType());
            }
        } catch (ResourceNotFoundException | BadRequestException e) {
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
    }
}
