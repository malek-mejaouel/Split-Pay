package com.splitpay.budget.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitpay.budget.entity.ProcessedEvent;
import com.splitpay.budget.repository.ProcessedEventRepository;
import com.splitpay.budget.service.SpendingTrackingService;
import com.splitpay.budget.service.SpendingTrackingService.Spending;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consomme {@code expense.created}, {@code expense.updated} et {@code expense.cancelled} (publies par l'expense-service)
 * pour tenir a jour le suivi des depenses par categorie.
 * <p>
 * Champs attendus dans {@code data} : {@code groupId}, {@code amount}, {@code category}
 * et, facultatif, {@code expenseDate} (ISO yyyy-MM-dd ; a defaut la date de l'evenement).
 * {@code expense.updated} porte en plus {@code previousAmount}, {@code previousCategory} et {@code previousExpenseDate}.
 * <p>
 * Idempotent : l'id de l'evenement est enregistre dans {@code processed_events} dans la
 * meme transaction que l'effet de bord, donc une redelivery est sans effet. Un message
 * illisible, de type inconnu ou sans les champs requis est logue puis acquitte au lieu
 * d'etre reessaye indefiniment.
 */
@Component
@Slf4j
public class ExpenseEventConsumer {

    private static final Set<String> HANDLED_TYPES = Set.of(
            EventTypes.EXPENSE_CREATED, EventTypes.EXPENSE_UPDATED, EventTypes.EXPENSE_CANCELLED);

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final SpendingTrackingService trackingService;

    public ExpenseEventConsumer(ObjectMapper objectMapper,
                                ProcessedEventRepository processedEventRepository,
                                SpendingTrackingService trackingService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.trackingService = trackingService;
    }

    @RabbitListener(queues = "${budget.rabbitmq.queue:budget.queue}")
    @Transactional
    public void onMessage(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);

        IncomingEvent event;
        try {
            event = objectMapper.readValue(body, IncomingEvent.class);
        } catch (Exception ex) {
            log.warn("Dropping unreadable message on {}: {}",
                    message.getMessageProperties().getConsumerQueue(), ex.getMessage());
            return;
        }

        if (event.eventId() == null || event.type() == null || !HANDLED_TYPES.contains(event.type())) {
            log.debug("Ignoring event of type {}", event.type());
            return;
        }
        if (processedEventRepository.existsById(event.eventId())) {
            log.debug("Event {} already processed, ignoring", event.eventId());
            return;
        }

        handle(event);
        processedEventRepository.save(new ProcessedEvent(event.eventId(), Instant.now()));
    }

    private void handle(IncomingEvent event) {
        Map<String, Object> data = event.data() == null ? Map.of() : event.data();
        UUID groupId = asUuid(data.get("groupId"));
        Spending current = spending(data, "amount", "category", "expenseDate", event.occurredAt());
        if (groupId == null || current == null) {
            log.warn("{} {} lacks groupId/amount/category, ignoring", event.type(), event.eventId());
            return;
        }
        switch (event.type()) {
            case EventTypes.EXPENSE_CREATED -> trackingService.recordExpense(
                    groupId, current.category(), current.amount(), current.date());
            case EventTypes.EXPENSE_CANCELLED -> trackingService.reverseExpense(
                    groupId, current.category(), current.amount(), current.date());
            case EventTypes.EXPENSE_UPDATED -> {
                Spending previous = spending(data, "previousAmount", "previousCategory", "previousExpenseDate",
                        event.occurredAt());
                if (previous == null) {
                    log.warn("{} {} lacks the previous amount/category, ignoring", event.type(), event.eventId());
                    return;
                }
                trackingService.replaceExpense(groupId, previous, current);
            }
            default -> throw new IllegalStateException("Unhandled event type " + event.type());
        }
    }

    /** Montant, categorie et date lus dans {@code data}, ou {@code null} s'il manque le montant ou la categorie. */
    private static Spending spending(Map<String, Object> data, String amountKey, String categoryKey, String dateKey,
                                     Instant fallbackDate) {
        BigDecimal amount = asAmount(data.get(amountKey));
        Object category = data.get(categoryKey);
        if (amount == null || category == null || category.toString().isBlank()) {
            return null;
        }
        return new Spending(category.toString().trim(), amount, asDate(data.get(dateKey), fallbackDate));
    }

    private static UUID asUuid(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static BigDecimal asAmount(Object value) {
        if (value == null) {
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(value.toString());
            return amount.signum() > 0 ? amount : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static LocalDate asDate(Object value, Instant fallback) {
        if (value != null) {
            try {
                return LocalDate.parse(value.toString().substring(0, Math.min(10, value.toString().length())));
            } catch (Exception ex) {
                // date illisible : on retombe sur la date de l'evenement
            }
        }
        return (fallback == null ? Instant.now() : fallback).atZone(ZoneOffset.UTC).toLocalDate();
    }

    /** Forme deserialisee de l'enveloppe commune ; {@code data} reste une map. */
    private record IncomingEvent(
            UUID eventId,
            String type,
            Instant occurredAt,
            String producer,
            Map<String, Object> data
    ) {
    }
}
