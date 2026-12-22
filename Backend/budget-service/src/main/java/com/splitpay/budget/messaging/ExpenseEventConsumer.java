package com.splitpay.budget.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitpay.budget.entity.ProcessedEvent;
import com.splitpay.budget.repository.ProcessedEventRepository;
import com.splitpay.budget.service.SpendingTrackingService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consomme {@code expense.created} et {@code expense.cancelled} (publies par l'expense-service)
 * pour tenir a jour le suivi des depenses par categorie.
 * <p>
 * Champs attendus dans {@code data} : {@code groupId}, {@code amount}, {@code category}
 * et, facultatif, {@code expenseDate} (ISO yyyy-MM-dd ; a defaut la date de l'evenement).
 * <p>
 * Idempotent : l'id de l'evenement est enregistre dans {@code processed_events} dans la
 * meme transaction que l'effet de bord, donc une redelivery est sans effet. Un message
 * illisible, de type inconnu ou sans les champs requis est logue puis acquitte au lieu
 * d'etre reessaye indefiniment.
 */
@Component
@Slf4j
public class ExpenseEventConsumer {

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

        boolean created = EventTypes.EXPENSE_CREATED.equals(event.type());
        boolean cancelled = EventTypes.EXPENSE_CANCELLED.equals(event.type());
        if (event.eventId() == null || !(created || cancelled)) {
            log.debug("Ignoring event of type {}", event.type());
            return;
        }
        if (processedEventRepository.existsById(event.eventId())) {
            log.debug("Event {} already processed, ignoring", event.eventId());
            return;
        }

        handle(event, created);
        processedEventRepository.save(new ProcessedEvent(event.eventId(), Instant.now()));
    }

    private void handle(IncomingEvent event, boolean created) {
        Map<String, Object> data = event.data();
        UUID groupId = asUuid(data == null ? null : data.get("groupId"));
        BigDecimal amount = asAmount(data == null ? null : data.get("amount"));
        String category = data == null || data.get("category") == null ? null : data.get("category").toString().trim();

        if (groupId == null || amount == null || category == null || category.isEmpty()) {
            log.warn("{} {} lacks groupId/amount/category, ignoring", event.type(), event.eventId());
            return;
        }
        LocalDate date = asDate(data.get("expenseDate"), event.occurredAt());

        if (created) {
            trackingService.recordExpense(groupId, category, amount, date);
        } else {
            trackingService.reverseExpense(groupId, category, amount, date);
        }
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
