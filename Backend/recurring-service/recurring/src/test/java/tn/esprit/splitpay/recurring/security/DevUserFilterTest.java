package tn.esprit.splitpay.recurring.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DevUserFilterTest {
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
            "dev-bob, 22222222-2222-2222-2222-222222222222",
            "b5b5595f-bb4f-4a46-8d7e-408ee0937510, b5b5595f-bb4f-4a46-8d7e-408ee0937510",
            "inconnu, 11111111-1111-1111-1111-111111111111",
            ", 11111111-1111-1111-1111-111111111111"
    })
    void exposesTheCallerAsJwtSubject(String header, String expectedSubject) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (header != null) {
            request.addHeader(DevUserFilter.HEADER, header);
        }

        new DevUserFilter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(expectedSubject, jwt.getSubject());
    }
}
