package tn.esprit.splitpay.settlement;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Default profile (Keycloak JWT): no token means 401, and the dev header is ignored. */
@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityTest {

    @Autowired MockMvc mvc;

    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void apiRequiresAToken() throws Exception {
        mvc.perform(get("/api/settlements/debts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/settlements/debts").header("X-Dev-User", "dev-alice"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminApiRequiresTheAdminRole() throws Exception {
        for (String role : new String[] {"STUDENT", "ADMIN"}) {
            org.mockito.Mockito.when(jwtDecoder.decode(role)).thenReturn(
                    org.springframework.security.oauth2.jwt.Jwt.withTokenValue(role).header("alg", "none").subject(role)
                            .claim("realm_access", java.util.Map.of("roles", java.util.List.of(role))).build());
        }
        mvc.perform(get("/api/settlements/admin/debts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/settlements/admin/debts").header("Authorization", "Bearer STUDENT"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/settlements/admin/debts").header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isOk());
    }

    @Test
    void internalEndpointAndHealthStayOpen() throws Exception {
        mvc.perform(get("/internal/debts/1/payable")).andExpect(status().isNotFound());   // reached, no such debt
        mvc.perform(get("/no-such-path").header("X-Dev-User", "dev-alice"))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus())
                        .isNotEqualTo(403));                                              // unknown path is not "forbidden"
        // public: never 401 (it may be 503 when a dependency such as RabbitMQ is down)
        mvc.perform(get("/actuator/health")).andExpect(result ->
                org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
    }
}
