package tn.esprit.splitpay.settlement.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.exception.RemoteNotFoundException;
import tn.esprit.splitpay.settlement.exception.ServiceUnavailableException;
import tn.esprit.splitpay.settlement.exception.TransferRefusedException;
import tn.esprit.splitpay.settlement.exception.WalletTimeoutException;

/**
 * Separate bean so the @CircuitBreaker proxy applies (a call from the same class would bypass it).
 * Outcomes (spec "timeout trap"):
 * 422 -> TransferRefusedException; connection refused / circuit open -> ServiceUnavailableException;
 * read timeout -> WalletTimeoutException (repayment stays PENDING, the Wallet event decides).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WalletGateway {

    private final WalletClient walletClient;

    @CircuitBreaker(name = "wallet", fallbackMethod = "walletUnavailable")
    public TransferResponse requestTransfer(TransferRequest req) {
        return walletClient.requestTransfer(req);
    }

    private TransferResponse walletUnavailable(TransferRequest req, Throwable t) {
        if (t instanceof TransferRefusedException e) {
            throw e;                                   // business refusal, not an outage
        }
        if (t instanceof RemoteNotFoundException) {
            throw new TransferRefusedException("WALLET_NOT_FOUND");
        }
        if (RemoteFailures.isReadTimeout(t)) {
            log.warn("Wallet read timeout for {}: outcome unknown, waiting for the Wallet event", req.reference());
            throw new WalletTimeoutException("Wallet did not answer in time");
        }
        log.warn("Wallet unavailable for {}: {}", req.reference(), t.toString());
        throw new ServiceUnavailableException("Wallet service unavailable");
    }
}
