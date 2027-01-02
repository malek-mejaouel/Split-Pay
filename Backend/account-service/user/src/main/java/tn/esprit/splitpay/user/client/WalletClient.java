package tn.esprit.splitpay.user.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/**
 * Wallet client (the wallet lives in budget-service). The name is resolved through Eureka, and the caller's
 * JWT is relayed by {@link FeignJwtRelayInterceptor} (default profile) so the
 * wallet service applies the same authorization rules as the gateway would.
 */
@FeignClient(name = "budget-service", contextId = "walletClient", path = "/api/wallets")
public interface WalletClient {

    @GetMapping("/by-user/{userId}")
    WalletResponse getWalletByUser(@PathVariable("userId") UUID userId);
}
