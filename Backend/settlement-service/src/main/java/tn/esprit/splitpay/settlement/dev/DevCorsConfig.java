package tn.esprit.splitpay.settlement.dev;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * TEMPORARY, "dev" profile only: lets the test console call the API even when the page is opened some other
 * way than http://localhost:8084/ (double-clicked file, IntelliJ's built-in preview on port 63342...).
 * Never enabled outside "dev": in the real setup only the Gateway calls this service.
 */
@Configuration
@Profile("dev")
public class DevCorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")      // includes "null", the origin of a page opened from disk
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
