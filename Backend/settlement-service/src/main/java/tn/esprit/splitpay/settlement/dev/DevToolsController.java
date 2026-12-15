package tn.esprit.splitpay.settlement.dev;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.client.ExpenseDto;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.exception.BadRequestException;
import tn.esprit.splitpay.settlement.exception.ResourceNotFoundException;
import tn.esprit.splitpay.settlement.messaging.RabbitConfig;
import tn.esprit.splitpay.settlement.messaging.events.EventEnvelope;
import tn.esprit.splitpay.settlement.messaging.events.ExpenseSplitConfirmedPayload;
import tn.esprit.splitpay.settlement.messaging.events.WalletTransferPayload;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.service.DebtService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * TEMPORARY, "dev" profile only: buttons for the test console. Events are published on the REAL
 * RabbitMQ exchanges, so Settlement's listeners, retries and DLQs run exactly as in production.
 */
@RestController
@RequestMapping("/dev")
@Profile("dev")
@RequiredArgsConstructor
public class DevToolsController {

    private final DevState state;
    private final RabbitTemplate rabbitTemplate;
    private final DebtService debtService;
    private final DebtRepository debtRepository;

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("walletMode", state.getWalletMode(), "expenseDown", state.isExpenseDown(),
                "expenses", state.expenseIds());
    }

    @PutMapping("/wallet-mode/{mode}")
    public Map<String, Object> walletMode(@PathVariable DevState.WalletMode mode) {
        state.setWalletMode(mode);
        return status();
    }

    @PutMapping("/expense-down/{down}")
    public Map<String, Object> expenseDown(@PathVariable boolean down) {
        state.setExpenseDown(down);
        return status();
    }

    /** What Wallet would publish once a transfer finishes. type = COMPLETED or FAILED. */
    public record WalletEventRequest(String type, String reference, String transactionId, BigDecimal amount,
                                     String reason) {
    }

    @PostMapping("/wallet-events")
    public Map<String, Object> walletEvent(@RequestBody WalletEventRequest req) {
        boolean completed = "COMPLETED".equalsIgnoreCase(req.type());
        String eventType = completed ? "WalletTransferCompleted" : "WalletTransferFailed";
        WalletTransferPayload payload = new WalletTransferPayload(req.transactionId(), req.reference(),
                req.amount(), completed ? Instant.now() : null,
                completed ? null : (req.reason() != null ? req.reason() : "INSUFFICIENT_FUNDS"));
        EventEnvelope<WalletTransferPayload> envelope = new EventEnvelope<>(java.util.UUID.randomUUID().toString(),
                eventType, Instant.now(), "wallet-service", payload);
        rabbitTemplate.convertAndSend(RabbitConfig.WALLET_EX,
                completed ? RabbitConfig.RK_TRANSFER_COMPLETED : RabbitConfig.RK_TRANSFER_FAILED, envelope);
        return Map.of("published", eventType, "envelope", envelope);
    }

    /**
     * Stores an expense in the fake Expense service, then publishes ExpenseSplitConfirmed on
     * expense.exchange. Settlement's listener fetches the shares back through Feign and creates the debts.
     */
    @PostMapping("/expenses")
    public Map<String, Object> confirmExpense(@RequestBody ExpenseDto expense) {
        if (expense.id() == null || expense.payerId() == null || expense.groupId() == null
                || expense.shares() == null || expense.shares().isEmpty()) {
            throw new BadRequestException("id, groupId, payerId and shares are required");
        }
        BigDecimal total = expense.amount() != null ? expense.amount()
                : expense.shares().stream().map(ExpenseDto.ShareDto::amountDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        ExpenseDto stored = new ExpenseDto(expense.id(), expense.groupId(), expense.payerId(), expense.title(), total,
                expense.currency() != null ? expense.currency() : "TND", "CONFIRMED", expense.shares());
        state.putExpense(stored);
        EventEnvelope<ExpenseSplitConfirmedPayload> envelope = EventEnvelope.of("ExpenseSplitConfirmed",
                new ExpenseSplitConfirmedPayload(stored.id(), stored.groupId(), stored.payerId(), total, stored.currency()));
        envelope = new EventEnvelope<>(envelope.eventId(), envelope.eventType(), envelope.occurredAt(),
                "expense-service", envelope.payload());
        rabbitTemplate.convertAndSend(RabbitConfig.EXPENSE_EX, RabbitConfig.RK_SPLIT_CONFIRMED, envelope);
        return Map.of("published", "ExpenseSplitConfirmed", "expense", stored);
    }

    /** Moves a debt's due date (e.g. to yesterday) so the overdue job can be tested today. */
    @PostMapping("/debts/{id}/due-date/{date}")
    @Transactional
    public Map<String, Object> setDueDate(@PathVariable Long id, @PathVariable LocalDate date) {
        Debt d = debtRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Debt " + id + " not found"));
        d.setDueDate(date);
        return Map.of("debtId", id, "dueDate", date);
    }

    /** Runs the daily overdue job now. */
    @PostMapping("/overdue/run")
    public Map<String, Object> runOverdue() {
        return Map.of("markedOverdue", debtService.markOverdueDebts());
    }

    @GetMapping("/events")
    public List<DevState.CapturedEvent> events() {
        return state.events();
    }

    @DeleteMapping("/events")
    public void clearEvents() {
        state.clearEvents();
    }
}
