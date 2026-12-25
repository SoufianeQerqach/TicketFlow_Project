package com.ticketflow.customerservice.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Maps Keycloak realm_access.roles (CLIENT, ORGANIZER, ADMIN) to Spring Security ROLE_* authorities. */
public class KeycloakJwtConverter implements Converter<Jwt, JwtAuthenticationToken> {

    public static final Set<String> ALLOWED_ROLES = Set.of("CLIENT", "ORGANIZER", "ADMIN");

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> roles) {
            for (Object role : roles) {
                if (role instanceof String name && ALLOWED_ROLES.contains(name.toUpperCase())) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + name.toUpperCase()));
                }
            }
        }
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }
}
