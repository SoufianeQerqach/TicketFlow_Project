package com.ticketflow.apigateway.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Edge security at the API Gateway (FR-006): validates JWT tokens and enforces the 3-role matrix
 * (CLIENT, ORGANIZER, ADMIN). Downstream services validate the JWT again (defense in depth).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers("/actuator/health", "/actuator/info").permitAll()
                        .pathMatchers(HttpMethod.GET, "/api/v1/events", "/api/v1/events/**").permitAll()
                        .pathMatchers(HttpMethod.GET, "/api/v1/tickets/verify/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/v1/customers/register").permitAll()
                        .pathMatchers(HttpMethod.POST, "/webhooks/telegram").permitAll()
                        .pathMatchers("/api/v1/assistant/**").permitAll()
                        .pathMatchers("/api/v1/admin/audit/**", "/api/v1/admin/bookings/audit/**",
                                "/api/v1/admin/payments/audit/**").hasRole("ADMIN")
                        .pathMatchers("/api/v1/admin/reports/summary").hasRole("ADMIN")
                        .pathMatchers("/api/v1/admin/**").hasAnyRole("ORGANIZER", "ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/v1/events", "/api/v1/events/**").hasAnyRole("ORGANIZER", "ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/v1/events/**").hasAnyRole("ORGANIZER", "ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/v1/events/**").hasAnyRole("ORGANIZER", "ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/v1/tickets/verify/*/use").hasAnyRole("ORGANIZER", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/v1/customers", "/api/v1/bookings",
                                "/api/v1/payments", "/api/v1/tickets").hasRole("ADMIN")
                        .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new KeycloakReactiveJwtConverter()))
                )
                .build();
    }
}
