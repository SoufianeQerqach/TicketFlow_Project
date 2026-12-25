package com.ticketflow.apigateway.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;

/**
 * Extracts only the three TicketFlow realm roles (CLIENT, ORGANIZER, ADMIN) from Keycloak JWTs.
 */
public class KeycloakReactiveJwtConverter implements Converter<Jwt, Mono<JwtAuthenticationToken>> {

    public static final Set<String> ALLOWED_ROLES = Set.of("CLIENT", "ORGANIZER", "ADMIN");

    @Override
    public Mono<JwtAuthenticationToken> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> roles) {
            for (Object role : roles) {
                if (role instanceof String name && ALLOWED_ROLES.contains(name.toUpperCase())) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + name.toUpperCase()));
                }
            }
        }
        return Mono.just(new JwtAuthenticationToken(jwt, authorities, jwt.getSubject()));
    }
}
