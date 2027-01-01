package tn.esprit.splitpay.settlement.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;

/**
 * Per-client Feign configuration. Deliberately NOT annotated with @Configuration,
 * so it applies only to the clients that reference it.
 */
public class FeignConfig {

    @Bean
    ErrorDecoder errorDecoder(ObjectMapper objectMapper) {
        return new RemoteErrorDecoder(objectMapper);
    }
}
