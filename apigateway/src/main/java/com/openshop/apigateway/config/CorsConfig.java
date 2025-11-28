package com.openshop.apigateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;

@Configuration
public class CorsConfig {

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration corsConfig = new CorsConfiguration();
        
        // Allow credentials (cookies, authorization headers, etc.)
        corsConfig.setAllowCredentials(true);
        
        // Allow specific origins (adjust based on your frontend URLs)
        corsConfig.setAllowedOriginPatterns(Arrays.asList(
            "http://localhost:5173",
            "http://localhost:5173/",
            "http://localhost:*",
            "http://openshop-ui:80",
            "http://openshop-ui.openshop.svc.cluster.local:80",
            "http://*.minikube.internal:*",
            "http://*:30090"
        ));
        
        // Allow all HTTP methods
        corsConfig.setAllowedMethods(Arrays.asList(
            "GET", 
            "POST", 
            "PUT", 
            "DELETE", 
            "PATCH", 
            "OPTIONS", 
            "HEAD"
        ));
        
        // Allow all headers
        corsConfig.setAllowedHeaders(Arrays.asList(
            "Origin",
            "Content-Type",
            "Accept",
            "Authorization",
            "X-Requested-With",
            "X-User-Name",
            "X-User-Role",
            "X-User-Id",
            "X-Gateway","X-Idempotency-Key"
        ));
        
        // Expose headers that the frontend might need to access
        corsConfig.setExposedHeaders(Arrays.asList(
            "Authorization",
            "Content-Type",
            "X-User-Name",
            "X-User-Role",
            "X-User-Id",
                "X-Idempotency-Key"
        ));
        
        // Cache preflight response for 1 hour
        corsConfig.setMaxAge(3600L);
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);
        
        return new CorsWebFilter(source);
    }
}
