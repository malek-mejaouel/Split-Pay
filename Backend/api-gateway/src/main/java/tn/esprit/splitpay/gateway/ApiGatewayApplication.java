package tn.esprit.splitpay.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SplitPay API gateway - single entry point for the Angular front-end.
 *
 * <p>Runs on the reactive stack (WebFlux / Netty) and resolves every
 * {@code lb://<SERVICE-ID>} route through Eureka.
 *
 * <p>{@code @EnableDiscoveryClient} is not needed: discovery is
 * auto-configured since Spring Cloud 2021.
 */
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
