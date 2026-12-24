package tn.esprit.splitpay.settlement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.DebtStatus;
import tn.esprit.splitpay.settlement.entity.PaymentMethod;
import tn.esprit.splitpay.settlement.entity.Repayment;
import tn.esprit.splitpay.settlement.entity.RepaymentStatus;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Admin endpoints: every debt is visible and manageable by ROLE_ADMIN, and by nobody else. */
@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class AdminDebtTest {

    private static final String DEBTS = "/api/settlements/admin/debts";

    @Autowired MockMvc mvc;
    @Autowired DebtRepository debts;
    @Autowired RepaymentRepository repayments;

    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean JwtDecoder jwtDecoder;

    private Debt debt;

    @BeforeEach
    void twoDebtsBetweenOtherPeople() {
        repayments.deleteAll();
        debts.deleteAll();
        saveDebt();
        debt = saveDebt();
        token("admin", "ADMIN");
        token("student", "STUDENT");
    }

    @Test
    void adminSeesEveryDebt() throws Exception {
        as("admin", get(DEBTS)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void adminSeesOneDebtWithItsRepayments() throws Exception {
        saveRepayment(RepaymentStatus.COMPLETED);
        as("admin", get(DEBTS + "/" + debt.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.repayments", hasSize(1)));
        as("admin", get(DEBTS + "/999999")).andExpect(status().isNotFound());
    }

    @Test
    void adminUpdatesAndCancelsADebtTheyAreNotPartOf() throws Exception {
        as("admin", patch(DEBTS + "/" + debt.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Fixed\",\"originalAmount\":15}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Fixed"))
                .andExpect(jsonPath("$.remainingAmount").value(15));
        as("admin", post(DEBTS + "/" + debt.getId() + "/cancel"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        as("admin", post(DEBTS + "/" + debt.getId() + "/cancel")).andExpect(status().isConflict());
    }

    @Test
    void repaymentRulesStillApplyToAdmins() throws Exception {
        saveRepayment(RepaymentStatus.COMPLETED);
        as("admin", post(DEBTS + "/" + debt.getId() + "/cancel")).andExpect(status().isConflict());
        as("admin", patch(DEBTS + "/" + debt.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalAmount\":15}")).andExpect(status().isConflict());
    }

    @Test
    void studentsAreRefusedEverywhere() throws Exception {
        String one = DEBTS + "/" + debt.getId();
        as("student", get(DEBTS)).andExpect(status().isForbidden());
        as("student", get(one)).andExpect(status().isForbidden());
        as("student", patch(one).contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}"))
                .andExpect(status().isForbidden());
        as("student", post(one + "/cancel")).andExpect(status().isForbidden());
        assertThat(debts.findById(debt.getId()).orElseThrow().getStatus()).isEqualTo(DebtStatus.PENDING);
    }

    @Test
    void devHeaderIsAdminOnlyForTheSeededAdmin() throws Exception {
        mvc.perform(get(DEBTS).header("X-Dev-User", "dev-admin")).andExpect(status().isOk());
        mvc.perform(get(DEBTS).header("X-Dev-User", "dev-alice")).andExpect(status().isForbidden());
        mvc.perform(get(DEBTS)).andExpect(status().isForbidden());
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private void token(String value, String role) {
        when(jwtDecoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg", "none")
                .subject("keycloak-" + value).claim("realm_access", Map.of("roles", List.of(role))).build());
    }

    private Debt saveDebt() {
        Debt d = new Debt();
        d.setGroupId(UUID.randomUUID());
        d.setCreditorId(UUID.randomUUID());
        d.setDebtorId(UUID.randomUUID());
        d.setOriginalAmount(new BigDecimal("11.000"));
        d.setRemainingAmount(new BigDecimal("11.000"));
        d.setDueDate(LocalDate.now().plusDays(7));
        d.setStatus(DebtStatus.PENDING);
        return debts.save(d);
    }

    private void saveRepayment(RepaymentStatus status) {
        Repayment r = new Repayment();
        r.setDebt(debt);
        r.setPayerId(debt.getDebtorId());
        r.setAmount(new BigDecimal("5.000"));
        r.setPaymentMethod(PaymentMethod.CASH);
        r.setPaymentDate(LocalDateTime.now());
        r.setStatus(status);
        r.setIdempotencyKey(UUID.randomUUID().toString());
        repayments.save(r);
    }
}
