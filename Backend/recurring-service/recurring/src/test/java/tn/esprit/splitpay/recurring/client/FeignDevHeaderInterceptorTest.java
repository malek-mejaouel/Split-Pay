package tn.esprit.splitpay.recurring.client;

import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import tn.esprit.splitpay.recurring.security.DevUserFilter;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FeignDevHeaderInterceptorTest {
    private final FeignDevHeaderInterceptor interceptor = new FeignDevHeaderInterceptor();

    @Test
    void replacesTheFakeBearerTokenWithTheDevHeader() {
        RequestTemplate template = new RequestTemplate();
        template.header(HttpHeaders.AUTHORIZATION, "Bearer dev-bob");

        interceptor.apply(template);

        assertEquals(List.of("dev-bob"), List.copyOf(template.headers().get(DevUserFilter.HEADER)));
        assertFalse(template.headers().containsKey(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void addsNothingWithoutCallerIdentity() {
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        assertFalse(template.headers().containsKey(DevUserFilter.HEADER));
    }
}
