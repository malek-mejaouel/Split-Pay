package tn.esprit.splitpay.recurring.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.esprit.splitpay.recurring.config.SecurityConfig;
import tn.esprit.splitpay.recurring.security.CurrentUserProvider;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;
import tn.esprit.splitpay.recurring.service.RecurringService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaîne de sécurité Keycloak réelle : seul le rôle ADMIN du realm ouvre /api/recurring/admin/**. */
@WebMvcTest({AdminRecurringController.class, RecurringController.class})
@Import(SecurityConfig.class)
class AdminRecurringSecurityTest {
    private static final UUID ID = UUID.randomUUID();
    private static final String ADMIN = "/api/recurring/admin";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private RecurringService recurringService;
    @MockitoBean
    private RecurringOccurrenceService occurrenceService;
    @MockitoBean
    private CurrentUserProvider currentUserProvider;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void tokens() {
        token("admin", Map.of("realm_access", Map.of("roles", List.of("STUDENT", "ADMIN"))));
        token("student", Map.of("realm_access", Map.of("roles", List.of("STUDENT"))));
        token("no-roles", Map.of("scope", "ADMIN"));
    }

    @Test
    void adminManagesEveryRule() throws Exception {
        when(recurringService.getAllAsAdmin(any())).thenReturn(Page.empty());

        mvc.perform(as("admin", get(ADMIN))).andExpect(status().isOk());
        mvc.perform(as("admin", active())).andExpect(status().isOk());
        mvc.perform(as("admin", delete(ADMIN + "/{id}", ID))).andExpect(status().isNoContent());
        mvc.perform(as("admin", post(ADMIN + "/occurrences/{id}/cancel", ID))).andExpect(status().isOk());

        verify(recurringService).setActiveAsAdmin(ID, false);
        verify(recurringService).deleteAsAdmin(ID);
        verify(occurrenceService).cancelOccurrenceAsAdmin(ID);
    }

    @Test
    void otherCallersAreRefused() throws Exception {
        for (String token : List.of("student", "no-roles")) {
            for (MockHttpServletRequestBuilder request : adminRequests()) {
                mvc.perform(as(token, request)).andExpect(status().isForbidden());
            }
        }
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(recurringService, occurrenceService);
    }

    @Test
    void regularRoutesStayOpenToSignedInUsers() throws Exception {
        mvc.perform(as("no-roles", get("/api/recurring").param("groupId", ID.toString())))
                .andExpect(status().isOk());
    }

    private static List<MockHttpServletRequestBuilder> adminRequests() {
        return List.of(
                get(ADMIN),
                put(ADMIN + "/{id}", ID).contentType(MediaType.APPLICATION_JSON).content("{}"),
                active(),
                delete(ADMIN + "/{id}", ID),
                get(ADMIN + "/{id}/occurrences", ID),
                post(ADMIN + "/occurrences/{id}/cancel", ID));
    }

    private static MockHttpServletRequestBuilder active() {
        return patch(ADMIN + "/{id}/active", ID).contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}");
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private void token(String value, Map<String, Object> claims) {
        when(jwtDecoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg", "none")
                .subject(value).claims(all -> all.putAll(claims)).build());
    }
}
