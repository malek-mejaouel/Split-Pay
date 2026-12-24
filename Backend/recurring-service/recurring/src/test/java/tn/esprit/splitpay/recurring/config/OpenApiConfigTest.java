package tn.esprit.splitpay.recurring.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiConfigTest {
    @Test
    void declaresBearerJwtAuthenticationForApiOperations() {
        OpenAPI openApi = new OpenApiConfig().recurringOpenApi();

        SecurityScheme scheme = openApi.getComponents()
                .getSecuritySchemes()
                .get(OpenApiConfig.BEARER_AUTH_SCHEME);

        assertNotNull(scheme);
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("bearer", scheme.getScheme());
        assertEquals("JWT", scheme.getBearerFormat());
        assertTrue(openApi.getSecurity().get(0).containsKey(OpenApiConfig.BEARER_AUTH_SCHEME));
    }
}
