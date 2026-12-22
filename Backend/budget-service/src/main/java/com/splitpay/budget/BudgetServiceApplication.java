package com.splitpay.budget;

import com.splitpay.budget.config.BudgetProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * Point d'entree du microservice de budgets de groupe (SplitPay - Budget Service).
 */
@SpringBootApplication
@EnableConfigurationProperties(BudgetProperties.class)
@EnableFeignClients
public class BudgetServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(BudgetServiceApplication.class, args);
    }
}
