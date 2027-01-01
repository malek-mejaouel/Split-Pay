package tn.esprit.splitpay.recurring.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tn.esprit.splitpay.recurring.security.DevUserFilter;

@Configuration
public class OpenApiConfig {
    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI recurringOpenApi() {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(
                        BEARER_AUTH_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME));
    }

    /** Champ X-Dev-User dans Swagger, uniquement quand il remplace le JWT. */
    @Bean
    @Profile("dev & !keycloak")
    public OpenApiCustomizer devUserHeader() {
        return openApi -> openApi.getPaths().values().forEach(path ->
                path.readOperations().forEach(operation -> operation.addParametersItem(new HeaderParameter()
                        .name(DevUserFilter.HEADER)
                        .required(false)
                        .description("Profil dev : dev-alice, dev-bob, dev-chloe, dev-admin ou un UUID SplitPay")
                        .schema(new StringSchema())
                        .example(DevUserFilter.DEFAULT_USER))));
    }
}
