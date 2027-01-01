package com.splitpay.savings.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.splitpay.savings.client.UserClient;
import com.splitpay.savings.client.dto.CurrentUserIdentityResponse;
import com.splitpay.savings.config.SecurityConfig;
import com.splitpay.savings.dto.ContributionResponse;
import com.splitpay.savings.dto.PageResponse;
import com.splitpay.savings.entity.ContributionStatus;
import com.splitpay.savings.security.CurrentUserProvider;
import com.splitpay.savings.service.SavingsContributionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SavingsContributionController.class)
@Import({SecurityConfig.class, CurrentUserProvider.class})
class SavingsContributionControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GOAL_ID = UUID.randomUUID();
    private static final UUID CONTRIBUTION_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SavingsContributionService contributionService;

    /** CurrentUserProvider resolves the JWT to a SplitPay profile through user-service. */
    @MockitoBean
    private UserClient userClient;

    @BeforeEach
    void resolveCallerProfile() {
        given(userClient.getCurrentUser()).willReturn(new CurrentUserIdentityResponse(USER_ID));
    }

    @Test
    void postCreatesPendingContribution() throws Exception {
        given(contributionService.create(eq(USER_ID), eq(GOAL_ID), any()))
                .willReturn(contribution(ContributionStatus.PENDING));

        mockMvc.perform(post("/api/savings/goals/{goalId}/contributions", GOAL_ID)
                        .with(studentJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 25.50, "description": "Versement"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/savings/contributions/" + CONTRIBUTION_ID))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(25.50));
    }

    @Test
    void getListsContributionsForGoal() throws Exception {
        given(contributionService.list(eq(USER_ID), eq(GOAL_ID), eq(null), eq(0), eq(20),
                eq(null), eq(null)))
                .willReturn(new PageResponse<>(List.of(contribution(ContributionStatus.PENDING)),
                        0, 20, 1, 1, true));

        mockMvc.perform(get("/api/savings/goals/{goalId}/contributions", GOAL_ID).with(studentJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].goalId").value(GOAL_ID.toString()));
    }

    @Test
    void putUpdatesPendingContribution() throws Exception {
        given(contributionService.update(eq(USER_ID), eq(CONTRIBUTION_ID), any()))
                .willReturn(contribution(ContributionStatus.PENDING));

        mockMvc.perform(put("/api/savings/contributions/{id}", CONTRIBUTION_ID)
                        .with(studentJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount": 30.00, "contributionDate": "2026-11-29"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(CONTRIBUTION_ID.toString()));
    }

    @Test
    void patchUpdatesContributionStatus() throws Exception {
        given(contributionService.updateStatus(eq(USER_ID), eq(CONTRIBUTION_ID), any()))
                .willReturn(contribution(ContributionStatus.COMPLETED));

        mockMvc.perform(patch("/api/savings/contributions/{id}/status", CONTRIBUTION_ID)
                        .with(studentJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "COMPLETED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void deleteCancelsContribution() throws Exception {
        mockMvc.perform(delete("/api/savings/contributions/{id}", CONTRIBUTION_ID).with(studentJwt()))
                .andExpect(status().isNoContent());
    }

    private ContributionResponse contribution(ContributionStatus status) {
        return new ContributionResponse(CONTRIBUTION_ID, GOAL_ID, new BigDecimal("25.50"),
                LocalDate.now(), null, "Versement", status);
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor studentJwt() {
        return jwt().jwt(token -> token.subject(USER_ID.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
    }
}
