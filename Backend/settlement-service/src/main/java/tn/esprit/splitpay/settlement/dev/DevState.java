package tn.esprit.splitpay.settlement.dev;

import lombok.Getter;
import lombok.Setter;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.client.ExpenseDto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TEMPORARY, "dev" profile only. In-memory state of the fake Wallet / Expense services and the
 * log of events Settlement published. Remove once the real services exist (Phase 10).
 */
@Component
@Profile("dev")
public class DevState {

    /** How the fake Wallet answers POST /api/wallets/transfers. */
    public enum WalletMode {
        ACCEPT,   // 202 + transactionId
        REFUSE,   // 422 INSUFFICIENT_FUNDS
        DOWN,     // 503
        SLOW      // answers after 7 s, longer than Feign's 5 s read timeout
    }

    @Getter @Setter
    private volatile WalletMode walletMode = WalletMode.ACCEPT;

    @Getter @Setter
    private volatile boolean expenseDown = false;

    private final Map<Long, ExpenseDto> expenses = new ConcurrentHashMap<>();
    private final Deque<CapturedEvent> events = new ArrayDeque<>();

    public void putExpense(ExpenseDto e) {
        expenses.put(e.id(), e);
    }

    public ExpenseDto expense(Long id) {
        return expenses.get(id);
    }

    public List<Long> expenseIds() {
        return expenses.keySet().stream().sorted().toList();
    }

    public synchronized void addEvent(CapturedEvent e) {
        events.addFirst(e);
        while (events.size() > 50) {
            events.removeLast();
        }
    }

    public synchronized List<CapturedEvent> events() {
        return new ArrayList<>(events);
    }

    public synchronized void clearEvents() {
        events.clear();
    }

    /** An event Settlement published on settlement.exchange, as Notification would receive it. */
    public record CapturedEvent(Instant receivedAt, String routingKey, String body) {
    }
}
