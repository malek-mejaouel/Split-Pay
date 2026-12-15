package tn.esprit.splitpay.settlement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Optional check before calling Wallet (clients.fraud.enabled). */
@FeignClient(name = "fraud-service", url = "${clients.fraud.url:}", configuration = FeignConfig.class)
public interface FraudClient {

    @GetMapping("/api/fraud/wallets/{userId}/authorization")
    FraudAuthorizationResponse authorization(@PathVariable("userId") Long userId);
}
