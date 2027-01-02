package tn.esprit.splitpay.recurring.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.dto.RecurringOccurrenceResponse;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;
import tn.esprit.splitpay.recurring.enums.SplitType;
import tn.esprit.splitpay.recurring.exception.GlobalExceptionHandler;
import tn.esprit.splitpay.recurring.service.RecurringService;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RecurringControllerTest {
    private static final UUID USER_ID = UUID.fromString("b5b5595f-bb4f-4a46-8d7e-408ee0937510");
    private static final String KEYCLOAK_SUBJECT = "0c1f7a52-6d0e-4d57-9a0b-3a1de2a5c001";
    private MockMvc mockMvc;
    private RecurringService recurringService;
    private RecurringOccurrenceService occurrenceService;

    @BeforeEach
    void setUp() {
        recurringService = mock(RecurringService.class);
        occurrenceService = mock(RecurringOccurrenceService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new RecurringController(recurringService, occurrenceService, jwt -> USER_ID, "expense-service"))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(KEYCLOAK_SUBJECT)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void createsValidRecurringExpenseWith201() throws Exception {
        UUID groupId = UUID.randomUUID();
        RecurringResponse response = new RecurringResponse(
                UUID.randomUUID(), groupId, USER_ID, "Courses", "Courses du foyer",
                new BigDecimal("25.00"), "TND",
                SplitType.EQUAL, Frequency.MONTHLY, LocalDate.of(2099, 1, 1), true, Instant.now());
        when(recurringService.create(any(), eq(USER_ID))).thenReturn(response);

        mockMvc.perform(post("/api/recurring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Courses",
                                  "description": "Courses du foyer",
                                  "amount": 25.00,
                                  "currency": "TND",
                                  "splitType": "EQUAL",
                                  "frequency": "MONTHLY",
                                  "nextDueDate": "2099-01-01",
                                  "groupId": "%s"
                                }
                                """.formatted(groupId)))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsNegativeAmount() throws Exception {
        mockMvc.perform(post("/api/recurring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest("\"amount\": -1.00,")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidFrequency() throws Exception {
        mockMvc.perform(post("/api/recurring")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest("\"frequency\": \"YEARLY\",")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsNonUuidIdentifier() throws Exception {
        mockMvc.perform(get("/api/recurring/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsRecurringListWithoutGroupId() throws Exception {
        mockMvc.perform(get("/api/recurring"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getsRecurringForOwner() throws Exception {
        UUID recurringId = UUID.randomUUID();
        when(recurringService.getById(recurringId, USER_ID))
                .thenReturn(recurringResponse(recurringId, USER_ID));

        mockMvc.perform(get("/api/recurring/{id}", recurringId))
                .andExpect(status().isOk());
    }

    @Test
    void allowsConfiguredServiceClientToReadRecurring() throws Exception {
        UUID recurringId = UUID.randomUUID();
        Jwt serviceJwt = Jwt.withTokenValue("service-token")
                .header("alg", "none")
                .subject("service-account")
                .claim("azp", "expense-service")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(serviceJwt));
        when(recurringService.getByIdForService(recurringId))
                .thenReturn(recurringResponse(recurringId, USER_ID));

        mockMvc.perform(get("/api/recurring/{id}", recurringId))
                .andExpect(status().isOk());
    }

    @Test
    void triggersAnOccurrence() throws Exception {
        UUID occurrenceId = UUID.randomUUID();
        RecurringOccurrenceResponse response = occurrenceResponse(
                occurrenceId, OccurrenceStatus.CONFIRMED, "expense-1");
        when(occurrenceService.trigger(occurrenceId, USER_ID, "test-token", false)).thenReturn(response);

        mockMvc.perform(post("/api/recurring/occurrences/{id}/trigger", occurrenceId))
                .andExpect(status().isOk());
    }

    @Test
    void createsOccurrenceWith201() throws Exception {
        UUID recurringId = UUID.randomUUID();
        UUID occurrenceId = UUID.randomUUID();
        when(occurrenceService.createOccurrence(eq(recurringId), any(), eq(USER_ID)))
                .thenReturn(occurrenceResponse(occurrenceId, OccurrenceStatus.PLANNED, null));

        mockMvc.perform(post("/api/recurring/{id}/occurrences", recurringId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scheduledDate": "2099-01-01",
                                  "amount": 25.00,
                                  "observations": "Premier loyer"
                                }
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsOccurrenceWithNegativeAmount() throws Exception {
        UUID recurringId = UUID.randomUUID();
        mockMvc.perform(post("/api/recurring/{id}/occurrences", recurringId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scheduledDate": "2099-01-01",
                                  "amount": -1.00
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatesAPlannedOccurrence() throws Exception {
        UUID occurrenceId = UUID.randomUUID();
        when(occurrenceService.updateOccurrence(eq(occurrenceId), any(), eq(USER_ID)))
                .thenReturn(occurrenceResponse(occurrenceId, OccurrenceStatus.PLANNED, null));

        mockMvc.perform(put("/api/recurring/occurrences/{occId}", occurrenceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scheduledDate": "2099-02-01",
                                  "amount": 30.00
                                }
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void cancelsAnOccurrence() throws Exception {
        UUID occurrenceId = UUID.randomUUID();
        when(occurrenceService.cancelOccurrence(occurrenceId, USER_ID))
                .thenReturn(occurrenceResponse(occurrenceId, OccurrenceStatus.CANCELLED, null));

        mockMvc.perform(post("/api/recurring/occurrences/{occId}/cancel", occurrenceId))
                .andExpect(status().isOk());
    }

    @Test
    void notifiesAnOccurrence() throws Exception {
        UUID occurrenceId = UUID.randomUUID();
        when(occurrenceService.notifyOccurrence(occurrenceId, USER_ID))
                .thenReturn(occurrenceResponse(occurrenceId, OccurrenceStatus.PLANNED, null));

        mockMvc.perform(post("/api/recurring/occurrences/{occId}/notify", occurrenceId))
                .andExpect(status().isOk());
    }

    private RecurringOccurrenceResponse occurrenceResponse(
            UUID occurrenceId, OccurrenceStatus status, String expenseId) {
        return new RecurringOccurrenceResponse(
                occurrenceId, UUID.randomUUID(), LocalDate.of(2099, 1, 1),
                new BigDecimal("25.00"), status, expenseId, null,
                status == OccurrenceStatus.PLANNED ? null : Instant.now(),
                status == OccurrenceStatus.CONFIRMED ? Instant.now() : null);
    }

    private RecurringResponse recurringResponse(UUID recurringId, UUID payerId) {
        return new RecurringResponse(
                recurringId, UUID.randomUUID(), payerId, "Courses", null,
                new BigDecimal("25.00"), "TND", SplitType.EQUAL, Frequency.MONTHLY,
                LocalDate.of(2099, 1, 1), true, Instant.now());
    }

    private String validRequest(String override) {
        if (override.startsWith("\"frequency\"")) {
            return """
                    {
                      "title": "Courses",
                      "amount": 25.00,
                      "currency": "TND",
                      "splitType": "EQUAL",
                      %s
                      "nextDueDate": "2099-01-01",
                      "groupId": "%s"
                    }
                    """.formatted(override, UUID.randomUUID());
        }
        return """
                {
                  "title": "Courses",
                  %s
                  "currency": "TND",
                  "splitType": "EQUAL",
                  "frequency": "MONTHLY",
                  "nextDueDate": "2099-01-01",
                  "groupId": "%s"
                }
                """.formatted(override, UUID.randomUUID());
    }
}
