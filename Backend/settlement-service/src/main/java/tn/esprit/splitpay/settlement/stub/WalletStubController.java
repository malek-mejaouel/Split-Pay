package tn.esprit.splitpay.settlement.stub;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.settlement.client.TransferRequest;
import tn.esprit.splitpay.settlement.messaging.RabbitConfig;
import tn.esprit.splitpay.settlement.messaging.events.EventEnvelope;
import tn.esprit.splitpay.settlement.messaging.events.WalletTransferPayload;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Stand-in for wallet-service while it does not exist ("stubs" profile only; application-stubs.yml points
 * clients.wallet.url here). Behaves like the real contract: answers 202 + transactionId, then publishes
 * WalletTransferCompleted on wallet.exchange, so the repayment is completed by Settlement's own listener.
 * A transfer above {@code stubs.wallet.balance} is refused with 422 INSUFFICIENT_FUNDS.
 * Delete this class and the profile once wallet-service is registered in Eureka.
 */
@Slf4j
@RestController
@RequestMapping("/stubs/wallet/api/wallets")
@Profile("stubs")
@RequiredArgsConstructor
public class WalletStubController {

    private final RabbitTemplate rabbitTemplate;

    @Value("${stubs.wallet.balance:1000}")
    private BigDecimal balance;

    @PostMapping("/transfers")
    public ResponseEntity<Map<String, String>> transfer(@RequestBody TransferRequest req) {
        if (req.amount().compareTo(balance) > 0) {
            return ResponseEntity.unprocessableEntity().body(Map.of("reason", "INSUFFICIENT_FUNDS"));
        }
        String transactionId = "TX-" + UUID.randomUUID().toString().substring(0, 8);
        CompletableFuture.runAsync(() -> publishCompleted(req, transactionId),
                CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS));
        log.info("[wallet stub] accepted {} for {} as {}", req.amount(), req.reference(), transactionId);
        return ResponseEntity.accepted().body(Map.of("transactionId", transactionId, "status", "ACCEPTED"));
    }

    private void publishCompleted(TransferRequest req, String transactionId) {
        WalletTransferPayload payload = new WalletTransferPayload(transactionId, req.reference(), req.amount(),
                Instant.now(), null);
        rabbitTemplate.convertAndSend(RabbitConfig.WALLET_EX, RabbitConfig.RK_TRANSFER_COMPLETED,
                new EventEnvelope<>(UUID.randomUUID().toString(), "WalletTransferCompleted", Instant.now(),
                        "wallet-service", payload));
    }
}
