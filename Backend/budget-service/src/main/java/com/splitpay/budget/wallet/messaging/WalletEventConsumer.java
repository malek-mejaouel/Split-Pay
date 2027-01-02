package com.splitpay.budget.wallet.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitpay.budget.wallet.config.WalletRabbitConfig;
import com.splitpay.budget.wallet.entity.WalletProcessedEvent;
import com.splitpay.budget.wallet.repository.WalletProcessedEventRepository;
import com.splitpay.budget.wallet.service.WalletService;
import com.splitpay.budget.wallet.service.WalletService.ExpenseCharge;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the wallet in step with the other services:
 * <ul>
 *   <li>{@code user.registered}: opens the wallet;</li>
 *   <li>{@code expense.created / updated / cancelled}: charges, adjusts or refunds an expense marked
 *       {@code paidFromWallet} (recurring expenses arrive the same way, with a {@code recurringId});</li>
 *   <li>{@code goal.cancelled / contribution.cancelled}: gives the money of the contributions back.</li>
 * </ul>
 * Idempotent: the event id is stored in the same transaction as the movement, so a redelivery does nothing.
 * An unreadable or incomplete message is logged and dropped; any other failure is retried, then dead-lettered.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WalletEventConsumer {

    private final ObjectMapper objectMapper;
    private final WalletProcessedEventRepository processedEvents;
    private final WalletService walletService;

    @RabbitListener(queues = WalletRabbitConfig.QUEUE)
    @Transactional
    public void onMessage(Message message) {
        JsonNode event;
        try {
            event = objectMapper.readTree(message.getBody());
        } catch (IOException ex) {
            log.warn("Dropping unreadable message: {}", ex.getMessage());
            return;
        }
        UUID eventId = uuid(event, "eventId");
        String type = event.path("type").asText("");
        if (eventId == null || !WalletEventTypes.CONSUMED.contains(type)) {
            log.warn("Ignoring event of type '{}'", type);
            return;
        }
        if (processedEvents.existsById(eventId)) {
            log.debug("Event {} already processed", eventId);
            return;
        }
        handle(type, event.path("data"));
        processedEvents.save(new WalletProcessedEvent(eventId, Instant.now()));
    }

    private void handle(String type, JsonNode data) {
        switch (type) {
            case WalletEventTypes.USER_REGISTERED -> {
                UUID userId = uuid(data, "userId");
                if (userId == null) {
                    log.warn("{} without a userId, ignoring", type);
                    return;
                }
                walletService.getOrCreate(userId);
            }
            case WalletEventTypes.EXPENSE_CREATED, WalletEventTypes.EXPENSE_UPDATED -> {
                ExpenseCharge charge = expenseCharge(data, data.path("paidFromWallet").asBoolean(false));
                if (charge == null) {
                    log.warn("{} without an expenseId, payerId or amount, ignoring", type);
                    return;
                }
                walletService.syncExpense(charge);
            }
            case WalletEventTypes.EXPENSE_CANCELLED -> {
                String expenseId = data.path("expenseId").asText("");
                if (expenseId.isBlank()) {
                    log.warn("{} without an expenseId, ignoring", type);
                    return;
                }
                walletService.syncExpense(new ExpenseCharge(expenseId, null, null,
                        data.path("title").asText("Expense"), false, false));
            }
            case WalletEventTypes.GOAL_CANCELLED, WalletEventTypes.CONTRIBUTION_CANCELLED -> {
                UUID userId = uuid(data, "userId");
                if (userId == null) {
                    log.warn("{} without a userId, ignoring", type);
                    return;
                }
                List<UUID> contributionIds = new ArrayList<>();
                data.path("contributionIds").forEach(node -> {
                    UUID id = parseUuid(node.asText());
                    if (id != null) {
                        contributionIds.add(id);
                    }
                });
                walletService.refundSavings(userId, contributionIds);
            }
            default -> throw new IllegalStateException("Unhandled event type " + type);
        }
    }

    /** {@code null} when a charge is asked for but a required field is missing. */
    private static ExpenseCharge expenseCharge(JsonNode data, boolean paidFromWallet) {
        String expenseId = data.path("expenseId").asText("");
        UUID payerId = uuid(data, "payerId");
        BigDecimal amount = data.path("amount").isNumber() ? data.path("amount").decimalValue() : null;
        if (expenseId.isBlank() || (paidFromWallet && (payerId == null || amount == null || amount.signum() <= 0))) {
            return null;
        }
        return new ExpenseCharge(expenseId, payerId, amount, data.path("title").asText("Expense"),
                data.hasNonNull("recurringId"), paidFromWallet);
    }

    private static UUID uuid(JsonNode node, String field) {
        return node.hasNonNull(field) ? parseUuid(node.get(field).asText()) : null;
    }

    private static UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
