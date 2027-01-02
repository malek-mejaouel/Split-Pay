package com.splitpay.savings.client;

import com.splitpay.savings.exception.ApiException;
import com.splitpay.savings.exception.ErrorCode;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * Fallback du {@link WalletClient} : un refus (solde insuffisant) n'est pas une panne. Dans tous les cas la
 * contribution reste PENDING et peut etre reessayee.
 */
@Component
@Slf4j
public class WalletClientFallbackFactory implements FallbackFactory<WalletClient> {

    @Override
    public WalletClient create(Throwable cause) {
        return request -> {
            if (cause instanceof FeignException.UnprocessableEntity) {
                throw new ApiException(ErrorCode.INSUFFICIENT_FUNDS,
                        "Your wallet balance is too low for this contribution. Top up your wallet and try again.");
            }
            log.warn("Portefeuille indisponible (contribution {}) : {}", request.contributionId(), cause.getMessage());
            throw new ApiException(ErrorCode.UPSTREAM_UNAVAILABLE,
                    "The wallet is unavailable. The contribution is still pending: try again in a moment.");
        };
    }
}
