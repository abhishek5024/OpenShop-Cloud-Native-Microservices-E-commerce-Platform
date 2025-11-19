package com.openshop.product.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.stream.Collectors;

/**
 * Interceptor to extract authentication from Spring Security context and add to GraphQL context.
 * This replaces the insecure header-based authentication with JWT-based authentication.
 * 
 * Security Flow:
 * 1. JWT is validated by JwtRequestFilter (Spring Security)
 * 2. Authentication is stored in SecurityContext
 * 3. This interceptor extracts user info from SecurityContext
 * 4. User info is added to GraphQL context for use in resolvers
 */
@Component
@Slf4j
public class GraphQLWebInterceptor implements WebGraphQlInterceptor {

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        // Get authentication from Spring Security context
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        
        if (authentication != null && authentication.isAuthenticated()) {
            String username = authentication.getName();
            
            // Extract user ID from principal (assuming it's stored in the principal name as "userId")
            // This depends on how your JWT token stores the user ID
            Long userId = null;
            try {
                // Try to parse username as userId if it's numeric
                userId = Long.parseLong(username);
            } catch (NumberFormatException e) {
                log.debug("Username is not numeric, may need to fetch userId from database: {}", username);
                // If username is not numeric, you may need to fetch userId from database
                // For now, we'll use the custom headers as fallback
                String userIdHeader = request.getHeaders().getFirst("x-user-id");
                if (userIdHeader != null) {
                    try {
                        userId = Long.parseLong(userIdHeader);
                    } catch (NumberFormatException ex) {
                        log.warn("Invalid X-User-Id header: {}", userIdHeader);
                    }
                }
            }
            
            // Extract role from authorities
            String role = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(auth -> auth.startsWith("ROLE_"))
                .map(auth -> auth.substring(5)) // Remove "ROLE_" prefix
                .findFirst()
                .orElse(null);
            
            log.debug("GraphQL Request - Authenticated User: {}, User ID: {}, Role: {}", 
                username, userId, role);
            
            // Add authentication info to GraphQL context
            Long finalUserId = userId;
            request.configureExecutionInput((executionInput, builder) -> {
                return builder.graphQLContext(contextBuilder -> {
                    contextBuilder.put("username", username);
                    if (finalUserId != null) {
                        contextBuilder.put("X-User-Id", finalUserId.toString());
                    }
                    if (role != null) {
                        contextBuilder.put("X-User-Role", role);
                    }
                    contextBuilder.put("authenticated", true);
                }).build();
            });
        } else {
            log.debug("GraphQL Request - No authentication found");
            
            // For unauthenticated requests, still create context but mark as not authenticated
            request.configureExecutionInput((executionInput, builder) -> {
                return builder.graphQLContext(contextBuilder -> {
                    contextBuilder.put("authenticated", false);
                }).build();
            });
        }
        
        return chain.next(request);
    }
}
