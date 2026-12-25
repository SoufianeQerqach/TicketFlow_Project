package com.ticketflow.paymentservice.audit;

import java.time.Instant;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepo repo;

    public AuditService(AuditLogRepo repo) {
        this.repo = repo;
    }

    public AuditLog record(String action, String resourceType, String resourceId, String correlationId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.getName() != null && !auth.getName().isBlank())
                ? auth.getName() : "system";
        String roles = auth == null ? "NONE" : auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));
        AuditLog saved = repo.save(new AuditLog(
                actor, roles.isBlank() ? "NONE" : roles, action, resourceType, resourceId, correlationId, Instant.now()));
        log.info("AUDIT actor={} roles={} action={} resource={}:{} correlationId={}",
                actor, saved.getActorRoles(), action, resourceType, resourceId, correlationId);
        return saved;
    }
}
