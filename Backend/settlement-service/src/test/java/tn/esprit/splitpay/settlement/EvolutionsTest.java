package tn.esprit.splitpay.settlement;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.esprit.splitpay.settlement.client.ExpenseGateway;
import tn.esprit.splitpay.settlement.client.WalletGateway;
import tn.esprit.splitpay.settlement.messaging.RabbitConfig;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 11: compensation, group simplification, reliability score. */
@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class EvolutionsTest {

    static final UUID GROUP = uid(20), A = uid(1), B = uid(2), C = uid(3), STRANGER = uid(99);

    /** Test user/group ids: 00000000-0000-0000-0000-0000000000NN. */
    static UUID uid(long n) {
        return UUID.fromString(String.format("00000000-0000-0000-0000-%012d", n));
    }
    static final String BASE = "/api/settlements/groups/" + GROUP;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DebtRepository debtRepository;
    @Autowired RepaymentRepository repaymentRepository;

    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean WalletGateway walletGateway;
    @MockitoBean ExpenseGateway expenseGateway;

    @BeforeEach
    void clean() {
        repaymentRepository.deleteAll();
        debtRepository.deleteAll();
    }

    // ------------------------------------------------------------ compensation

    @Test
    void compensationFromTheSpec() throws Exception {
        long aOwesB = debt(B, A, "50");   // creditor B, debtor A
        long bOwesA = debt(A, B, "30");

        call(post(BASE + "/compensations").content(body(aOwesB, bOwesA, "comp-1")), A)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(30.0))
                .andExpect(jsonPath("$.debtA.remainingAmount").value(20.0))
                .andExpect(jsonPath("$.debtA.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.debtB.remainingAmount").value(0.0))
                .andExpect(jsonPath("$.debtB.status").value("SETTLED"))
                .andExpect(jsonPath("$.repaymentA.paymentMethod").value("COMPENSATION"))
                .andExpect(jsonPath("$.repaymentA.status").value("COMPLETED"))
                .andExpect(jsonPath("$.repaymentB.status").value("COMPLETED"));

        // Same request again (double click): nothing changes
        call(post(BASE + "/compensations").content(body(aOwesB, bOwesA, "comp-1")), B)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.debtA.remainingAmount").value(20.0));
        assertThat(repaymentRepository.count()).isEqualTo(2);

        // A COMPENSATION repayment is a financial record: it cannot be modified or cancelled
        long rId = repaymentRepository.findByIdempotencyKey("comp-1-A").orElseThrow().getId();
        call(post("/api/settlements/repayments/" + rId + "/cancel"), A).andExpect(status().isConflict());

        // Usual events go out after commit
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.settled"), any(Object.class));
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.partially-paid"), any(Object.class));
    }

    @Test
    void compensationHoldsBackPendingRepayments() throws Exception {
        long aOwesB = debt(B, A, "50");
        long bOwesA = debt(A, B, "30");
        // B has a pending cash repayment of 25 on its 30: only 5 is payable
        call(post("/api/settlements/debts/" + bOwesA + "/repayments")
                .content("{\"amount\":25,\"paymentMethod\":\"CASH\",\"idempotencyKey\":\"cash-pend\"}"), B)
                .andExpect(status().isCreated());

        call(post(BASE + "/compensations").content(body(aOwesB, bOwesA, null)), A)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(5.0))
                .andExpect(jsonPath("$.debtB.status").value("PARTIALLY_PAID"));
    }

    @Test
    void compensationErrors() throws Exception {
        long aOwesB = debt(B, A, "50");
        long bOwesA = debt(A, B, "30");
        long aOwesC = debt(C, A, "10");

        call(post(BASE + "/compensations").content(body(aOwesB, bOwesA, null)), STRANGER).andExpect(status().isForbidden());
        call(post(BASE + "/compensations").content(body(aOwesB, aOwesC, null)), A).andExpect(status().isBadRequest());
        call(post(BASE + "/compensations").content(body(aOwesB, aOwesB, null)), A).andExpect(status().isBadRequest());
        call(post("/api/settlements/groups/999/compensations").content(body(aOwesB, bOwesA, null)), A)
                .andExpect(status().isBadRequest());
        call(post(BASE + "/compensations").content(body(aOwesB, 123456L, null)), A).andExpect(status().isNotFound());

        call(post("/api/settlements/debts/" + bOwesA + "/cancel"), A).andExpect(status().isOk());
        call(post(BASE + "/compensations").content(body(aOwesB, bOwesA, null)), A).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------ simplification

    @Test
    void simplificationOfAChain() throws Exception {
        // A owes B 10, B owes C 10  ->  one suggested transfer: A pays C 10
        debt(B, A, "10");
        debt(C, B, "10");

        call(get(BASE + "/simplification"), B)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openDebtCount").value(2))
                .andExpect(jsonPath("$.suggestedTransferCount").value(1))
                .andExpect(jsonPath("$.transfers[0].fromUserId").value(A.toString()))
                .andExpect(jsonPath("$.transfers[0].toUserId").value(C.toString()))
                .andExpect(jsonPath("$.transfers[0].amount").value(10.0));

        call(get(BASE + "/simplification"), STRANGER).andExpect(status().isForbidden());
        // Read-only: nothing changed
        assertThat(debtRepository.findAll()).allSatisfy(d -> assertThat(d.getStatus().name()).isEqualTo("PENDING"));
    }

    @Test
    void greedyMatchGivesAtMostNMinusOneTransfers() {
        Map<UUID, BigDecimal> net = new LinkedHashMap<>();
        net.put(uid(1), new BigDecimal("-40"));
        net.put(uid(2), new BigDecimal("-20"));
        net.put(uid(3), new BigDecimal("35"));
        net.put(uid(4), new BigDecimal("25"));
        var transfers = tn.esprit.splitpay.settlement.service.GroupInsightServiceAccess.greedy(net);
        assertThat(transfers.size()).isLessThanOrEqualTo(3);
        BigDecimal moved = transfers.stream().map(t -> t.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(moved).isEqualByComparingTo("60");
    }

    // ------------------------------------------------------------ reliability

    @Test
    void reliabilityScore() throws Exception {
        long onTime = debt(B, A, "10");
        long late = debt(C, A, "10");
        settle(onTime, A, B, "10", "r1");
        settle(late, A, C, "10", "r2");
        // Pretend the second one was due last week, so it was settled late
        var d = debtRepository.findById(late).orElseThrow();
        d.setDueDate(LocalDate.now().minusDays(7));
        debtRepository.save(d);

        call(get(BASE + "/reliability"), B)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].memberId").value(A.toString()))
                .andExpect(jsonPath("$.members[0].settledCount").value(2))
                .andExpect(jsonPath("$.members[0].onTimeCount").value(1))
                .andExpect(jsonPath("$.members[0].score").value(50.0));
    }

    // ------------------------------------------------------------ helpers

    private long debt(UUID creditor, UUID debtor, String amount) throws Exception {
        String res = call(post("/api/settlements/debts").content("{\"groupId\":\"" + GROUP + "\",\"debtorId\":\"" + debtor
                + "\",\"originalAmount\":" + amount + "}"), creditor)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private void settle(long debtId, UUID debtor, UUID creditor, String amount, String key) throws Exception {
        String res = call(post("/api/settlements/debts/" + debtId + "/repayments")
                .content("{\"amount\":" + amount + ",\"paymentMethod\":\"CASH\",\"idempotencyKey\":\"" + key + "\"}"), debtor)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long rId = json.readTree(res).get("id").asLong();
        call(post("/api/settlements/repayments/" + rId + "/confirm"), creditor).andExpect(status().isOk());
    }

    private String body(long a, long b, String key) {
        return "{\"debtA\":" + a + ",\"debtB\":" + b + (key == null ? "" : ",\"idempotencyKey\":\"" + key + "\"") + "}";
    }

    private ResultActions call(MockHttpServletRequestBuilder req, UUID user) throws Exception {
        return mvc.perform(req.header("X-Dev-User", user.toString()).contentType(MediaType.APPLICATION_JSON));
    }
}
