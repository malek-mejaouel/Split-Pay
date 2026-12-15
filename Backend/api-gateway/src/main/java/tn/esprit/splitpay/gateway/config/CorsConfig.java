package tn.esprit.splitpay.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * CORS for the Angular front-end.
 *
 * <p>CORS is a <em>gateway</em> concern: the browser only ever talks to this
 * component (port 8080), so declaring the policy here removes the need for a
 * {@code @CrossOrigin} on every controller of every microservice.
 *
 * <p>Implemented as a {@link CorsWebFilter} bean rather than through the
 * {@code spring.cloud.gateway.server.webflux.globalcors.*} properties so the
 * policy keeps working across gateway releases that rename their property
 * namespace.
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();

        // With credentials enabled the "*" wildcard is illegal on origins,
        // so the allowed origins are listed explicitly. Use
        // setAllowedOriginPatterns when you also serve the SPA from the LAN,
        // e.g. add "http://192.168.*.*:4200".
        config.setAllowedOrigins(List.of(
                "http://localhost:4200",
                "http://127.0.0.1:4200"
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Location"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }
}
