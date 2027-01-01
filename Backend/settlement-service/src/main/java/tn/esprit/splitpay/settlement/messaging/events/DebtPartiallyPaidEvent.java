package tn.esprit.splitpay.settlement.messaging.events;

/** Spring (in-process) event, sent to RabbitMQ only after the transaction commits. */
public record DebtPartiallyPaidEvent(DebtPartiallyPaidPayload payload) {
}
