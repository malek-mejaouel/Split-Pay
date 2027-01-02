package com.splitpay.savings.client;

import com.splitpay.savings.client.dto.SavingsDebitRequest;
import com.splitpay.savings.client.dto.SavingsDebitResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Client OpenFeign vers le portefeuille, heberge par le budget-service, protege par Resilience4j
 * (circuit breaker + retry) avec un fallback.
 */
@FeignClient(name = "budget-service", contextId = "walletClient", fallbackFactory = WalletClientFallbackFactory.class)
public interface WalletClient {

    @PostMapping("/api/wallets/savings-debits")
    @CircuitBreaker(name = "walletService")
    @Retry(name = "walletService")
    SavingsDebitResponse debit(@RequestBody SavingsDebitRequest request);
}
