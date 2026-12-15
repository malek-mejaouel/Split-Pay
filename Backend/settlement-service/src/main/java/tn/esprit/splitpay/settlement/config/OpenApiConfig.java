package tn.esprit.splitpay.settlement.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.splitpay.settlement.security.CurrentUserProvider;

/**
 * Swagger UI: http://localhost:8084/swagger-ui.html
 * Every public endpoint gets an X-User-Id field, since the caller's identity comes from that header
 * (until Keycloak replaces it in Phase 10).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI settlementOpenApi() {
        return new OpenAPI().info(new Info()
                .title("SplitPay Settlement-Service")
                .version("0.0.1")
                .description("Debts between group members and their repayments. "
                        + "Set X-User-Id to act as a user (e.g. 1 = creditor, 2 = debtor)."));
    }

    @Bean
    OpenApiCustomizer userIdHeader() {
        return openApi -> openApi.getPaths().forEach((path, item) -> {
            if (!path.startsWith("/api/settlements")) {
                return;     // /internal/** is called service-to-service, without a user
            }
            item.readOperations().forEach(op -> op.addParametersItem(new HeaderParameter()
                    .name(CurrentUserProvider.HEADER)
                    .required(true)
                    .description("Id of the calling user (from the Gateway; JWT sub later)")
                    .schema(new IntegerSchema().format("int64"))
                    .example(1)));
        });
    }
}
