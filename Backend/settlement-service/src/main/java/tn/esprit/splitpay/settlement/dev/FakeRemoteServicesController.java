package tn.esprit.splitpay.settlement.dev;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.splitpay.settlement.client.ExpenseDto;
import tn.esprit.splitpay.settlement.client.TransferRequest;

import java.util.Map;
import java.util.UUID;

/**
 * TEMPORARY, "dev" profile only: stand-ins for Wallet and Expense, so every flow can be tested before the
 * teammates' services exist. Settlement calls them through its real Feign clients (application-dev.yml
 * points clients.*.url here), so the ErrorDecoder, timeouts and circuit breakers are exercised for real.
 */
@Slf4j
@RestController
@RequestMapping("/dev")
@Profile("dev")
@RequiredArgsConstructor
public class FakeRemoteServicesController {

    private final DevState state;

    /** Fake Wallet: POST /api/wallets/transfers. Behaviour chosen in the test console. */
    @PostMapping("/fake-wallet/api/wallets/transfers")
    public ResponseEntity<?> transfer(@RequestBody TransferRequest req) throws InterruptedException {
        log.info("[fake wallet] {} mode={}", req, state.getWalletMode());
        return switch (state.getWalletMode()) {
            case ACCEPT -> ResponseEntity.accepted().body(Map.of(
                    "transactionId", "TX-" + UUID.randomUUID().toString().substring(0, 8),
                    "status", "ACCEPTED"));
            case REFUSE -> ResponseEntity.unprocessableEntity().body(Map.of("reason", "INSUFFICIENT_FUNDS"));
            case DOWN -> ResponseEntity.status(503).body(Map.of("error", "wallet down"));
            case SLOW -> {
                Thread.sleep(7000);   // longer than the 5 s Feign read timeout
                yield ResponseEntity.accepted().body(Map.of(
                        "transactionId", "TX-SLOW-" + UUID.randomUUID().toString().substring(0, 8),
                        "status", "ACCEPTED"));
            }
        };
    }

    /** Fake Expense: GET /api/expenses/{id} with its shares. */
    @GetMapping("/fake-expense/api/expenses/{id}")
    public ResponseEntity<?> expense(@PathVariable Long id) {
        if (state.isExpenseDown()) {
            return ResponseEntity.status(503).body(Map.of("error", "expense down"));
        }
        ExpenseDto e = state.expense(id);
        return e == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(e);
    }
}
