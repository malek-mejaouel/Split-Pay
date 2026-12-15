package tn.esprit.splitpay.user.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * API description published at /v3/api-docs and browsable at /swagger-ui.html.
 * <p>
 * Both credentials are declared, and the one that actually applies to the running
 * profile becomes the global requirement, so "Try it out" works without any manual
 * tweaking: {@code bearerAuth} (Keycloak JWT) by default, {@code devUser}
 * (the X-Dev-User header) in dev.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    @Profile("!dev | keycloak")
    OpenAPI keycloakSecuredApi(@Value("${spring.application.name:user-service}") String applicationName) {
        return build(applicationName, "bearerAuth");
    }

    @Bean
    @Profile("dev & !keycloak")
    OpenAPI devSecuredApi(@Value("${spring.application.name:user-service}") String applicationName) {
        return build(applicationName, "devUser");
    }

    private OpenAPI build(String applicationName, String securityScheme) {
        return new OpenAPI()
                .info(new Info()
                        .title("SplitPay - " + applicationName)
                        .version("v1")
                        .description("""
                                User profiles, KYC and groups of the SplitPay platform.
                                Identity and tokens are owned by Keycloak; this service only stores profiles.
                                """))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Keycloak access token (default profile)"))
                        .addSecuritySchemes("devUser", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Dev-User")
                                .description("dev-alice, dev-bob, dev-chloe (STUDENT) or dev-admin (ADMIN) - dev profile only")))
                .addSecurityItem(new SecurityRequirement().addList(securityScheme));
    }
}
