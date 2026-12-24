package tn.esprit.splitpay.settlement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tn.esprit.splitpay.settlement.client.*;
import tn.esprit.splitpay.settlement.exception.ServiceUnavailableException;
import tn.esprit.splitpay.settlement.exception.TransferRefusedException;
import tn.esprit.splitpay.settlement.exception.WalletTimeoutException;
import tn.esprit.splitpay.settlement.messaging.RabbitConfig;
import tn.esprit.splitpay.settlement.messaging.SettlementEventListener;
import tn.esprit.splitpay.settlement.messaging.events.EventEnvelope;
import tn.esprit.splitpay.settlement.messaging.events.ExpenseSplitConfirmedPayload;
import tn.esprit.splitpay.settlement.messaging.events.WalletTransferPayload;
import tn.esprit.splitpay.settlement.repository.DebtRepository;
import tn.esprit.splitpay.settlement.repository.RepaymentRepository;
import tn.esprit.splitpay.settlement.service.DebtService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the test scenarios of the spec (Phases 2 to 9) against an in-memory database.
 * Wallet, Expense and RabbitMQ are replaced by mocks.
 */
@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class SettlementFlowTest {

    static final UUID GROUP = uid(10), CREDITOR = uid(1), DEBTOR = uid(2), STRANGER = uid(99);

    /** Test user/group ids: 00000000-0000-0000-0000-0000000000NN. */
    static UUID uid(long n) {
        return UUID.fromString(String.format("00000000-0000-0000-0000-%012d", n));
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired DebtRepository debtRepository;
    @Autowired RepaymentRepository repaymentRepository;
    @Autowired DebtService debtService;
    @Autowired SettlementEventListener listener;

    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean WalletGateway walletGateway;
    @MockitoBean ExpenseGateway expenseGateway;

    @BeforeEach
    void clean() {
        repaymentRepository.deleteAll();
        debtRepository.deleteAll();
    }

    // ------------------------------------------------------------ Phase 2: Debt CRUD

    @Test
    void debtCrudAndErrors() throws Exception {
        long id = createDebt("100.000");

        call(get("/api/settlements/debts?role=CREDITOR"), CREDITOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        call(get("/api/settlements/debts/" + id), DEBTOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.remainingAmount").value(100.0));
        call(patch("/api/settlements/debts/" + id).content("{\"description\":\"Dinner\",\"originalAmount\":120}"), CREDITOR)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Dinner"))
                .andExpect(jsonPath("$.remainingAmount").value(120.0));

        // Error cases from the spec
        call(post("/api/settlements/debts").content(debtBody(DEBTOR, "0")), CREDITOR).andExpect(status().isBadRequest());
        call(post("/api/settlements/debts").content(debtBody(CREDITOR, "10")), CREDITOR).andExpect(status().isBadRequest());
        call(get("/api/settlements/debts/" + id), STRANGER).andExpect(status().isForbidden());
        call(get("/api/settlements/debts/424242"), CREDITOR).andExpect(status().isNotFound());
        call(patch("/api/settlements/debts/" + id).content("{\"description\":\"x\"}"), DEBTOR).andExpect(status().isForbidden());

        call(post("/api/settlements/debts/" + id + "/cancel"), CREDITOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        call(post("/api/settlements/debts/" + id + "/cancel"), CREDITOR).andExpect(status().isConflict());

    }

    // ------------------------------------------------------------ Phase 3 + 4 + 8: cash scenario

    @Test
    void cashScenarioBalanceAndEvents() throws Exception {
        long debt = createDebt("100.000");

        long r1 = repay(debt, "40", "CASH", "k1").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).id();

        // Phase 4: internal endpoint holds back the pending cash repayment
        mvc.perform(get("/internal/debts/" + debt + "/payable")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingAmount").value(40.0))
                .andExpect(jsonPath("$.payableAmount").value(60.0));

        call(post("/api/settlements/repayments/" + r1 + "/confirm"), DEBTOR).andExpect(status().isForbidden());
        call(post("/api/settlements/repayments/" + r1 + "/confirm"), CREDITOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        call(get("/api/settlements/debts/" + debt), CREDITOR)
                .andExpect(jsonPath("$.remainingAmount").value(60.0))
                .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"));

        // Balance
        call(get("/api/settlements/groups/" + GROUP + "/balance"), DEBTOR)
                .andExpect(jsonPath("$.totalIOwe").value(60.0))
                .andExpect(jsonPath("$.net").value(-60.0));
        call(get("/api/settlements/groups/" + GROUP + "/balance"), CREDITOR)
                .andExpect(jsonPath("$.totalOwedToMe").value(60.0));

        // 70 on a remaining 60 -> 409
        repay(debt, "70", "CASH", "k2").andExpect(status().isConflict());
        // Two pending cash repayments of 40 on 60 -> the second gets 409
        long r2 = repay(debt, "40", "CASH", "k3").andExpect(status().isCreated()).id();
        repay(debt, "40", "CASH", "k4").andExpect(status().isConflict());
        // Same idempotencyKey twice -> same id
        assertThat(repay(debt, "40", "CASH", "k3").andExpect(status().isCreated()).id()).isEqualTo(r2);

        // Modify then cancel the pending one (debtor), then pay the rest
        call(patch("/api/settlements/repayments/" + r2).content("{\"amount\":50}"), DEBTOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(50.0));
        call(post("/api/settlements/repayments/" + r2 + "/cancel"), DEBTOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        long r3 = repay(debt, "60", "CASH", "k5").andExpect(status().isCreated()).id();
        call(post("/api/settlements/repayments/" + r3 + "/confirm"), CREDITOR).andExpect(status().isOk());
        call(get("/api/settlements/debts/" + debt), DEBTOR)
                .andExpect(jsonPath("$.status").value("SETTLED"))
                .andExpect(jsonPath("$.remainingAmount").value(0.0))
                .andExpect(jsonPath("$.repayments.length()").value(3));

        // Modify a confirmed repayment -> 409; repay a SETTLED debt -> 409
        call(patch("/api/settlements/repayments/" + r3).content("{\"amount\":10}"), DEBTOR).andExpect(status().isConflict());
        repay(debt, "1", "CASH", "k6").andExpect(status().isConflict());

        // Phase 8: one DebtPartiallyPaid and one DebtSettled, published after commit
        verify(rabbitTemplate, times(1)).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.partially-paid"), any(Object.class));
        verify(rabbitTemplate, times(1)).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.settled"), any(Object.class));
    }

    @Test
    void creditorRejectsCash() throws Exception {
        long debt = createDebt("50");
        long r = repay(debt, "50", "CASH", "rej").id();
        call(post("/api/settlements/repayments/" + r + "/reject"), CREDITOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("REJECTED_BY_CREDITOR"));
        call(post("/api/settlements/debts/" + debt + "/cancel"), CREDITOR).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ Phase 5: the four Wallet outcomes

    @Test
    void walletAccepted_thenCompletedByEvent() throws Exception {
        when(walletGateway.requestTransfer(any())).thenReturn(new TransferResponse("TX-1001", "ACCEPTED"));
        long debt = createDebt("100");

        long r = repay(debt, "40", "WALLET", "w1").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.transactionId").value("TX-1001")).id();

        // WALLET repayments cannot be modified or cancelled
        call(post("/api/settlements/repayments/" + r + "/cancel"), DEBTOR).andExpect(status().isConflict());

        // Phase 6: the Wallet event completes it; a duplicate changes nothing
        WalletTransferPayload p = new WalletTransferPayload("TX-1001", "REPAYMENT-" + r, new BigDecimal("40.000"), Instant.now(), null);
        listener.onWalletTransfer(new EventEnvelope<>("e-1", "WalletTransferCompleted", Instant.now(), "wallet-service", p));
        listener.onWalletTransfer(new EventEnvelope<>("e-1", "WalletTransferCompleted", Instant.now(), "wallet-service", p));

        call(get("/api/settlements/debts/" + debt), DEBTOR)
                .andExpect(jsonPath("$.remainingAmount").value(60.0))
                .andExpect(jsonPath("$.status").value("PARTIALLY_PAID"));
        verify(rabbitTemplate, times(1)).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.partially-paid"), any(Object.class));
    }

    @Test
    void walletRefused_is422_andFailed() throws Exception {
        when(walletGateway.requestTransfer(any())).thenThrow(new TransferRefusedException("INSUFFICIENT_FUNDS"));
        long debt = createDebt("100");
        repay(debt, "40", "WALLET", "w2").andExpect(status().isUnprocessableEntity());
        assertThat(repaymentRepository.findByIdempotencyKey("w2").orElseThrow().getFailureReason()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void walletDown_is503_andFailed() throws Exception {
        when(walletGateway.requestTransfer(any())).thenThrow(new ServiceUnavailableException("Wallet service unavailable"));
        long debt = createDebt("100");
        repay(debt, "40", "WALLET", "w3").andExpect(status().isServiceUnavailable());
        assertThat(repaymentRepository.findByIdempotencyKey("w3").orElseThrow().getFailureReason()).isEqualTo("WALLET_UNAVAILABLE");
    }

    @Test
    void walletTimeout_staysPending_thenFailedByEvent() throws Exception {
        when(walletGateway.requestTransfer(any())).thenThrow(new WalletTimeoutException("timeout"));
        long debt = createDebt("100");
        long r = repay(debt, "40", "WALLET", "w4").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING")).id();

        WalletTransferPayload p = new WalletTransferPayload("TX-9", "REPAYMENT-" + r, null, null, "INSUFFICIENT_FUNDS");
        listener.onWalletTransfer(new EventEnvelope<>("e-2", "WalletTransferFailed", Instant.now(), "wallet-service", p));
        call(get("/api/settlements/repayments/" + r), CREDITOR)
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.transactionId").value("TX-9"));
    }

    @Test
    void unknownRepaymentEventGoesToDlq() {
        WalletTransferPayload p = new WalletTransferPayload("TX-nope", "REPAYMENT-999999", null, null, null);
        assertThatThrownBy(() -> listener.onWalletTransfer(
                new EventEnvelope<>("e-3", "WalletTransferCompleted", Instant.now(), "wallet-service", p)))
                .isInstanceOf(org.springframework.amqp.AmqpRejectAndDontRequeueException.class);
    }

    // ------------------------------------------------------------ Phase 7: debts from an expense

    @Test
    void expenseSplitCreatesDebtsOnce() {
        when(expenseGateway.getExpenseWithShares("exp-77")).thenReturn(new ExpenseDto("exp-77", GROUP, CREDITOR, "Groceries",
                new BigDecimal("100.000"), "TND", "CONFIRMED", List.of(
                new ExpenseDto.ShareDto(CREDITOR, new BigDecimal("25.000")),
                new ExpenseDto.ShareDto(uid(2), new BigDecimal("25.000")),
                new ExpenseDto.ShareDto(uid(3), new BigDecimal("25.000")),
                new ExpenseDto.ShareDto(uid(4), new BigDecimal("25.000")))));
        var event = new EventEnvelope<>("e-4", "ExpenseSplitConfirmed", Instant.now(), "expense-service",
                new ExpenseSplitConfirmedPayload("exp-77", GROUP, CREDITOR, new BigDecimal("100.000"), "TND", null, null));

        listener.onExpenseSplitConfirmed(event);
        listener.onExpenseSplitConfirmed(event);   // duplicate delivery

        assertThat(debtRepository.findAll()).hasSize(3)
                .allSatisfy(d -> assertThat(d.getCreditorId()).isEqualTo(CREDITOR));
        verify(expenseGateway, times(1)).getExpenseWithShares("exp-77");
    }

    @Test
    void expenseDownIsRethrownForRetry() {
        when(expenseGateway.getExpenseWithShares("exp-78")).thenThrow(new ServiceUnavailableException("down"));
        var event = new EventEnvelope<>("e-5", "ExpenseSplitConfirmed", Instant.now(), "expense-service",
                new ExpenseSplitConfirmedPayload("exp-78", GROUP, CREDITOR, BigDecimal.TEN, "TND", null, null));
        assertThatThrownBy(() -> listener.onExpenseSplitConfirmed(event)).isInstanceOf(ServiceUnavailableException.class);
    }

    /** The exact message expense-service publishes on splitpay.events, read by the real converter. */
    @Test
    void debtsFromTheSharesOfTheEvent() throws Exception {
        String body = """
                {"eventId":"%s","type":"expense.split.confirmed","occurredAt":"2026-12-24T10:15:30.123Z",
                 "producer":"expense-service","data":{"expenseId":12,"groupId":"%s","payerId":"%s",
                 "title":"Courses","totalAmount":100.00,"category":"food","expenseDate":"2026-12-24",
                 "shares":[{"memberId":"%s","amountDue":60.00},{"memberId":"%s","amountDue":40.00}]}}
                """.formatted(UUID.randomUUID(), GROUP, CREDITOR, CREDITOR, DEBTOR);
        EventEnvelope<ExpenseSplitConfirmedPayload> event =
                json.readValue(body, new com.fasterxml.jackson.core.type.TypeReference<>() { });

        listener.onExpenseSplitConfirmed(event);
        listener.onExpenseSplitConfirmed(event);   // duplicate delivery

        verifyNoInteractions(expenseGateway);
        assertThat(debtRepository.findAll()).singleElement().satisfies(debt -> {
            assertThat(debt.getExpenseId()).isEqualTo("12");
            assertThat(debt.getGroupId()).isEqualTo(GROUP);
            assertThat(debt.getCreditorId()).isEqualTo(CREDITOR);
            assertThat(debt.getDebtorId()).isEqualTo(DEBTOR);
            assertThat(debt.getOriginalAmount()).isEqualByComparingTo("40");
            assertThat(debt.getCurrency()).isEqualTo("TND");
            assertThat(debt.getDescription()).isEqualTo("Courses");
        });
    }

    // ------------------------------------------------------------ Phase 9: overdue

    @Test
    void overdueJobMarksLateDebts() throws Exception {
        long debt = createDebt("30");
        var d = debtRepository.findById(debt).orElseThrow();
        d.setDueDate(LocalDate.now().minusDays(1));
        debtRepository.save(d);

        assertThat(debtService.markOverdueDebts()).isEqualTo(1);
        call(get("/api/settlements/debts/" + debt), DEBTOR).andExpect(jsonPath("$.status").value("OVERDUE"));
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.SETTLEMENT_EX), eq("debt.overdue"), any(Object.class));

        // A partial repayment keeps it OVERDUE; full payment settles it
        long r = repay(debt, "10", "CASH", "o1").id();
        call(post("/api/settlements/repayments/" + r + "/confirm"), CREDITOR);
        call(get("/api/settlements/debts/" + debt), DEBTOR).andExpect(jsonPath("$.status").value("OVERDUE"));
        long r2 = repay(debt, "20", "CASH", "o2").id();
        call(post("/api/settlements/repayments/" + r2 + "/confirm"), CREDITOR);
        call(get("/api/settlements/debts/" + debt), DEBTOR).andExpect(jsonPath("$.status").value("SETTLED"));
    }

    // ------------------------------------------------------------ helpers

    private long createDebt(String amount) throws Exception {
        String body = call(post("/api/settlements/debts").content(debtBody(DEBTOR, amount)), CREDITOR)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private String debtBody(UUID debtorId, String amount) {
        return "{\"groupId\":\"" + GROUP + "\",\"debtorId\":\"" + debtorId + "\",\"originalAmount\":" + amount
                + ",\"description\":\"test\"}";
    }

    private Result repay(long debt, String amount, String method, String key) throws Exception {
        return new Result(call(post("/api/settlements/debts/" + debt + "/repayments")
                .content("{\"amount\":" + amount + ",\"paymentMethod\":\"" + method + "\",\"idempotencyKey\":\"" + key + "\"}"), DEBTOR));
    }

    private ResultActions call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, UUID user)
            throws Exception {
        return mvc.perform(req.header("X-Dev-User", user.toString()).contentType(MediaType.APPLICATION_JSON));
    }

    private record Result(ResultActions actions) {
        Result andExpect(org.springframework.test.web.servlet.ResultMatcher m) throws Exception {
            actions.andExpect(m);
            return this;
        }

        long id() throws Exception {
            JsonNode n = new ObjectMapper().readTree(actions.andReturn().getResponse().getContentAsString());
            return n.get("id").asLong();
        }
    }
}
