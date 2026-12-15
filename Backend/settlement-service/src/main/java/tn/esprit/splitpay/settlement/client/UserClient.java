package tn.esprit.splitpay.settlement.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.UUID;

/**
 * user-service (account-service), resolved through Eureka. Only used with a Keycloak JWT, to turn the
 * token subject into the SplitPay user id. The caller's identity is relayed by {@link FeignIdentityRelay}.
 */
@FeignClient(name = "user-service", path = "/api/users", url = "${clients.user.url:}")
public interface UserClient {

    @GetMapping("/me")
    CurrentUser getCurrentUser();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CurrentUser(UUID id) {
    }
}
