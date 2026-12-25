package com.ticketflow.customerservice.controllers;

import com.ticketflow.customerservice.entities.TelegramLink;
import com.ticketflow.customerservice.service.TelegramLinkService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Telegram account linking endpoints (FR-017).
 * Code generation and revocation are strictly scoped to the authenticated JWT subject.
 */
@RestController
public class TelegramLinkController {

    private final TelegramLinkService service;

    public TelegramLinkController(TelegramLinkService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/me/telegram/link-code")
    public LinkCodeResponse generateLinkCode(@AuthenticationPrincipal Jwt jwt) {
        TelegramLink link = service.generateCode(jwt.getSubject());
        return new LinkCodeResponse(link.getLinkCode(), link.getExpiresAt(), link.getStatus().name());
    }

    @GetMapping("/api/v1/me/telegram")
    public LinkStatusResponse getStatus(@AuthenticationPrincipal Jwt jwt) {
        Optional<TelegramLink> active = service.getActiveLink(jwt.getSubject());
        return active.map(l -> new LinkStatusResponse(true, l.getTelegramChatId(), l.getLinkedAt()))
                .orElseGet(() -> new LinkStatusResponse(false, null, null));
    }

    @DeleteMapping("/api/v1/me/telegram")
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal Jwt jwt) {
        service.revokeAll(jwt.getSubject());
        return ResponseEntity.noContent().build();
    }

    /** Consumed by the trusted bot/admin service to bind a Telegram chat using a single-use code. */
    @PostMapping("/api/v1/customers/telegram/verify")
    public VerifyResponse verify(@Valid @RequestBody VerifyRequest request) {
        TelegramLink linked = service.verifyAndBind(request.code(), request.telegramChatId());
        return new VerifyResponse(linked.getCustomerSub(), linked.getTelegramChatId(), linked.getStatus().name());
    }

    public record LinkCodeResponse(String code, Instant expiresAt, String status) {}
    public record LinkStatusResponse(boolean linked, String telegramChatId, Instant linkedAt) {}
    public record VerifyRequest(@NotBlank String code, @NotBlank String telegramChatId) {}
    public record VerifyResponse(String customerSub, String telegramChatId, String status) {}
}
