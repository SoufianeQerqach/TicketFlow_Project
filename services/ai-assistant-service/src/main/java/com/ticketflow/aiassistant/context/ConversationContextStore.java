package com.ticketflow.aiassistant.context;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Ephemeral in-memory conversation context with TTL and explicit reset (FR-024, §7.1).
 * Raw conversation content is never persisted to a database by default.
 */
@Component
public class ConversationContextStore {

    private static final int MAX_TURNS = 10;

    private final Duration ttl;
    private final ConcurrentHashMap<String, SessionEntry> sessions = new ConcurrentHashMap<>();

    public ConversationContextStore(
            @Value("${ticketflow.assistant.context-ttl:30m}") Duration ttl) {
        this.ttl = ttl;
    }

    public List<String> getHistory(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return List.of();
        }
        SessionEntry entry = sessions.get(sessionId);
        if (entry == null || entry.expiresAt.isBefore(Instant.now())) {
            sessions.remove(sessionId);
            return List.of();
        }
        return List.copyOf(entry.messages);
    }

    public void append(String sessionId, String turn) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        sessions.compute(sessionId, (k, existing) -> {
            List<String> msgs = (existing == null || existing.expiresAt.isBefore(now))
                    ? new ArrayList<>()
                    : new ArrayList<>(existing.messages);
            msgs.add(turn);
            if (msgs.size() > MAX_TURNS) {
                msgs = new ArrayList<>(msgs.subList(msgs.size() - MAX_TURNS, msgs.size()));
            }
            return new SessionEntry(msgs, now.plus(ttl));
        });
    }

    public void reset(String sessionId) {
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

    private record SessionEntry(List<String> messages, Instant expiresAt) {
    }
}
