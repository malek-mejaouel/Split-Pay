package tn.esprit.splitpay.recurring.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.UUID;

/**
 * user-service (account-service), résolu via Eureka. Traduit l'identité Keycloak de l'appelant en
 * identifiant de profil SplitPay ; le jeton est relayé par {@link FeignJwtRelayInterceptor}.
 */
@FeignClient(name = "user-service", path = "/api/users", url = "${clients.user.url:}",
        configuration = UserClientConfig.class)
public interface UserClient {
    @GetMapping("/me")
    CurrentUser getCurrentUser();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CurrentUser(UUID id) {
    }
}
