package tn.esprit.splitpay.settlement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** The wallet lives in budget-service. url empty = resolved through Eureka by name; set clients.wallet.url to call WireMock directly. */
@FeignClient(name = "budget-service", contextId = "walletClient", url = "${clients.wallet.url:}", configuration = FeignConfig.class)
public interface WalletClient {

    @PostMapping("/api/wallets/transfers")
    TransferResponse requestTransfer(@RequestBody TransferRequest request);
}
