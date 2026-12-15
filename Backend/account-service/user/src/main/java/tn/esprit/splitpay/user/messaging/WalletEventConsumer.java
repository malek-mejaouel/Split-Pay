package tn.esprit.splitpay.user.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.user.entity.ProcessedEvent;
import tn.esprit.splitpay.user.repository.ProcessedEventRepository;
import tn.esprit.splitpay.user.repository.UserRepository;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Consumes {@code wallet.created} to flag the user profile once wallet-service
 * has opened the wallet.
 * <p>
 * Idempotent: the event id is recorded in {@code processed_events} in the same
 * transaction as the side effect, so a redelivery is a no-op. A malformed or
 * unknown payload is logged and acknowledged instead of being retried forever.
 */
@Component
public class WalletEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(WalletEventConsumer.class);

    private final JsonMapper jsonMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final UserRepository userRepository;

    public WalletEventConsumer(JsonMapper jsonMapper,
                               ProcessedEventRepository processedEventRepository,
                               UserRepository userRepository) {
        this.jsonMapper = jsonMapper;
        this.processedEventRepository = processedEventRepository;
        this.userRepository = userRepository;
    }

    @RabbitListener(queues = "${splitpay.events.queue:account.queue}")
    @Transactional
    public void onMessage(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);

        IncomingEvent event;
        try {
            event = jsonMapper.readValue(body, IncomingEvent.class);
        } catch (Exception ex) {
            log.warn("Dropping unreadable message on {}: {}", message.getMessageProperties().getConsumerQueue(), ex.getMessage());
            return;
        }

        if (event.eventId() == null || !EventTypes.WALLET_CREATED.equals(event.type())) {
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
            log.warn("wallet.created {} carries no usable userId, ignoring", event.eventId());
            return;
        }

        userRepository.findById(userId).ifPresentOrElse(
                user -> {
                    user.setWalletCreated(true);
                    userRepository.save(user);
                    log.debug("Wallet flagged as created for user {}", userId);
                },
                () -> log.warn("wallet.created {} references unknown user {}, ignoring", event.eventId(), userId));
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

    /** Deserialized form of the shared envelope; {@code data} stays a plain map on purpose. */
    private record IncomingEvent(
            UUID eventId,
            String type,
            Instant occurredAt,
            String producer,
            Map<String, Object> data
    ) {
    }
}
