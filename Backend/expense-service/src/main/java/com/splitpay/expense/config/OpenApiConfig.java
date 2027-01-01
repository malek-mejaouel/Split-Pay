package com.splitpay.expense.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI expenseOpenApi(@Value("${server.servlet.context-path:/}") String contextPath) {
        return new OpenAPI()
                .info(new Info()
                        .title("SplitPay - Expense Service")
                        .version("1.0")
                        .description("Depenses communes d'un groupe et repartition des montants (EQUAL, PERCENTAGE, EXACT)"))
                // URL relative, avec le context-path : "Try it out" fonctionne en direct comme via la Gateway
                .servers(List.of(new Server().url(contextPath).description("Expense Service")));
    }
}
