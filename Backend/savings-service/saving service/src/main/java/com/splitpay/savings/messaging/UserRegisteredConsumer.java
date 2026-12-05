package com.splitpay.savings.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitpay.savings.entity.GoalStatus;
import com.splitpay.savings.entity.ProcessedEvent;
import com.splitpay.savings.entity.SavingsGoal;
import com.splitpay.savings.repository.ProcessedEventRepository;
import com.splitpay.savings.repository.SavingsGoalRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consomme {@code user.registered} (publie par le user-service) pour creer un
 * objectif d'epargne de bienvenue au nouvel utilisateur.
 * <p>
 * Idempotent : l'id de l'evenement est enregistre dans {@code processed_events}
 * dans la meme transaction que l'effet de bord, donc une redelivery est sans
 * effet. Un message illisible ou de type inconnu est logue puis acquitte au lieu
 * d'etre reessaye indefiniment.
 */
@Component
@Slf4j
public class UserRegisteredConsumer {

    static final String WELCOME_GOAL_NAME = "Objectif de bienvenue";
    private static final BigDecimal WELCOME_GOAL_TARGET = new BigDecimal("50.00");

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final SavingsGoalRepository goalRepository;

    public UserRegisteredConsumer(ObjectMapper objectMapper,
                                  ProcessedEventRepository processedEventRepository,
                                  SavingsGoalRepository goalRepository) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.goalRepository = goalRepository;
    }

    @RabbitListener(queues = "${savings.rabbitmq.queue:savings.queue}")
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

        if (event.eventId() == null || !EventTypes.USER_REGISTERED.equals(event.type())) {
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
        UUID userId = asUuid(event.data() == null ? null : event.data().get("userId"));
        if (userId == null) {
            log.warn("user.registered {} carries no usable userId, ignoring", event.eventId());
            return;
        }

        if (goalRepository.existsByUserIdAndNameIgnoreCase(userId, WELCOME_GOAL_NAME)) {
            log.debug("Welcome goal already present for user {}, ignoring", userId);
            return;
        }

        SavingsGoal welcomeGoal = SavingsGoal.builder()
                .userId(userId)
                .name(WELCOME_GOAL_NAME)
                .description("Objectif cree automatiquement a l'inscription.")
                .targetAmount(WELCOME_GOAL_TARGET)
                .status(GoalStatus.IN_PROGRESS)
                .build();
        goalRepository.save(welcomeGoal);
        log.info("Welcome savings goal created for newly registered user {}", userId);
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
