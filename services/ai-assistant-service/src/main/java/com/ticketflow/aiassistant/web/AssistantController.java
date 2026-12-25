package com.ticketflow.aiassistant.web;

import com.ticketflow.aiassistant.service.AssistantOrchestrator;
import com.ticketflow.aiassistant.service.AssistantOrchestrator.AssistantReply;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    private final AssistantOrchestrator orchestrator;

    public AssistantController(AssistantOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @PostMapping("/chat")
    public AssistantReply chat(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody ChatRequest request) {
        String sessionId = (request.sessionId() == null || request.sessionId().isBlank())
                ? UUID.randomUUID().toString()
                : request.sessionId().trim();
        String bearer = extractBearer(authorization);
        return orchestrator.handle(sessionId, request.message(), bearer);
    }

    /** Explicit conversation context reset (FR-024). */
    @DeleteMapping("/context/{sessionId}")
    public ResponseEntity<Void> resetContext(@PathVariable String sessionId) {
        orchestrator.resetContext(sessionId);
        return ResponseEntity.noContent().build();
    }

    private static String extractBearer(String authorization) {
        if (authorization == null) return null;
        String trimmed = authorization.trim();
        return trimmed.regionMatches(true, 0, "Bearer ", 0, 7) ? trimmed.substring(7).trim() : null;
    }

    public record ChatRequest(String sessionId, @NotBlank String message) {
    }
}
