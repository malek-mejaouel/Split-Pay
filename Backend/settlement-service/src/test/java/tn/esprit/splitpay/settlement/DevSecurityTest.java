package tn.esprit.splitpay.settlement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.splitpay.settlement.client.UserClient;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.repository.DebtRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** dev profile: a signed-in user must never be mistaken for the default dev user. */
@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class DevSecurityTest {

    private static final UUID ALICE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Autowired MockMvc mvc;
    @Autowired DebtRepository debts;

    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean UserClient userClient;

    @BeforeEach
    void aliceHasOneDebt() {
        debts.deleteAll();
        Debt debt = new Debt();
        debt.setGroupId(UUID.randomUUID());
        debt.setCreditorId(ALICE);
        debt.setDebtorId(BOB);
        debt.setOriginalAmount(new BigDecimal("11.000"));
        debt.setRemainingAmount(new BigDecimal("11.000"));
        debt.setCurrency("TND");
        debt.setDueDate(LocalDate.now().plusDays(7));
        debt.setStatus(DebtStatus.PENDING);
        debts.save(debt);
    }

    @Test
    void newSignedInUserSeesNoDebts() throws Exception {
        signIn(UUID.randomUUID());
        mvc.perform(get("/api/settlements/debts").header("Authorization", "Bearer token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void tokenWinsOverDevHeader() throws Exception {
        signIn(UUID.randomUUID());
        mvc.perform(get("/api/settlements/debts").header("Authorization", "Bearer token")
                        .header("X-Dev-User", "dev-alice"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void signedInUserSeesTheirOwnDebts() throws Exception {
        signIn(BOB);
        mvc.perform(get("/api/settlements/debts").header("Authorization", "Bearer token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void invalidTokenIsRefused() throws Exception {
        when(jwtDecoder.decode("token")).thenThrow(new BadJwtException("invalid"));
        mvc.perform(get("/api/settlements/debts").header("Authorization", "Bearer token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void devHeaderStillWorksWithoutToken() throws Exception {
        mvc.perform(get("/api/settlements/debts").header("X-Dev-User", "dev-alice"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    private void signIn(UUID userId) {
        when(jwtDecoder.decode("token")).thenReturn(
                Jwt.withTokenValue("token").header("alg", "none").subject("keycloak-subject").build());
        when(userClient.getCurrentUser()).thenReturn(new UserClient.CurrentUser(userId));
    }
}
