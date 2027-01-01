package tn.esprit.splitpay.recurring;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;
import tn.esprit.splitpay.recurring.config.RecurringProperties;

@SpringBootApplication
@EnableScheduling
@EnableFeignClients
@EnableDiscoveryClient
@EnableConfigurationProperties(RecurringProperties.class)
public class RecurringApplication {

    public static void main(String[] args) {
        SpringApplication.run(RecurringApplication.class, args);
    }

}
