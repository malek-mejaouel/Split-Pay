package tn.esprit.splitpay.settlement.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.splitpay.settlement.security.DevUserFilter;

/**
 * Swagger UI: http://localhost:8084/swagger-ui.html
 * With Keycloak, authorize with a bearer token. With the dev profile, fill the X-Dev-User field
 * (dev-alice, dev-bob, dev-chloe or a SplitPay user UUID).
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearer-jwt";

    @Bean
    OpenAPI settlementOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SplitPay Settlement-Service")
                        .version("0.0.1")
                        .description("Debts between group members and their repayments."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    OpenApiCustomizer devUserHeader() {
        return openApi -> openApi.getPaths().forEach((path, item) -> {
            if (!path.startsWith("/api/settlements")) {
                return;     // /internal/** is called service-to-service, without a user
            }
            item.readOperations().forEach(op -> op.addParametersItem(new HeaderParameter()
                    .name(DevUserFilter.HEADER)
                    .required(false)
                    .description("dev profile only: dev-alice, dev-bob, dev-chloe or a SplitPay user UUID")
                    .schema(new StringSchema())
                    .example("dev-alice")));
        });
    }
}
