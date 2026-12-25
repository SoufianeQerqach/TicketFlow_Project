package com.ticketflow.aiassistant.service;

import com.ticketflow.aiassistant.context.ConversationContextStore;
import com.ticketflow.aiassistant.llm.LlmProvider;
import com.ticketflow.aiassistant.mcp.McpClient;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Orchestrates user intent, FR-018 read-only guardrails, MCP tool calls and LLM synthesis.
 */
@Service
public class AssistantOrchestrator {

    private static final int REGEX_FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    private static final Pattern MUTATION_INTENT = Pattern.compile(
            "\\b(réserver|reserver|acheter|payer|annuler|rembourser|book|buy|pay|cancel|refund)\\b",
            REGEX_FLAGS);
    private static final Pattern PERSONAL_BOOKINGS_INTENT = Pattern.compile(
            "\\b(mes réservations|mes reservations|my bookings|ma commande|mes commandes)\\b",
            REGEX_FLAGS);
    private static final Pattern EVENT_ID_PATTERN = Pattern.compile(
            "(?:événement|evenement|event)\\s*#?(\\d+)", REGEX_FLAGS);
    private static final Pattern DISCOVERY_INTENT = Pattern.compile(
            "\\b(événements|evenements|events|concert|concerts|catalogue|spectacle|match|chercher|search)\\b",
            REGEX_FLAGS);

    private final McpClient mcpClient;
    private final LlmProvider llmProvider;
    private final ConversationContextStore contextStore;

    public AssistantOrchestrator(
            McpClient mcpClient, LlmProvider llmProvider, ConversationContextStore contextStore) {
        this.mcpClient = mcpClient;
        this.llmProvider = llmProvider;
        this.contextStore = contextStore;
    }

    public AssistantReply handle(String sessionId, String userMessage, String userBearerToken) {
        if (userMessage == null || userMessage.isBlank()) {
            return new AssistantReply(sessionId, "Veuillez saisir une question.", null, false);
        }
        String trimmed = userMessage.trim();
        if (trimmed.length() > 1000) {
            return new AssistantReply(sessionId,
                    "Votre message est trop long (maximum 1000 caractères). Merci de le raccourcir.",
                    null, false);
        }

        // FR-018: Never execute transactional mutations from natural language alone
        if (MUTATION_INTENT.matcher(trimmed).find()) {
            String refusal = "Par sécurité (règle FR-018), l'assistant ne peut pas créer de réservation, "
                    + "traiter un paiement ou annuler une commande directement par message. "
                    + "Veuillez utiliser l'interface Web TicketFlow pour confirmer cette action.";
            contextStore.append(sessionId, "USER: " + trimmed);
            contextStore.append(sessionId, "ASSISTANT: " + refusal);
            return new AssistantReply(sessionId, refusal, null, true);
        }

        List<String> history = contextStore.getHistory(sessionId);
        String toolName = null;
        Object toolData = null;

        try {
            if (PERSONAL_BOOKINGS_INTENT.matcher(trimmed).find()) {
                if (userBearerToken == null || userBearerToken.isBlank()) {
                    String needLink = "Pour consulter vos réservations personnelles, veuillez d'abord lier votre "
                            + "compte TicketFlow via un code unique depuis votre espace client.";
                    return new AssistantReply(sessionId, needLink, null, false);
                }
                toolName = "get_my_bookings";
                McpClient.McpResult res = mcpClient.callTool(toolName, Map.of("page", 0, "size", 10), userBearerToken);
                if (res.error()) {
                    return new AssistantReply(sessionId, "Erreur lors de la consultation : " + res.message(), toolName, false);
                }
                toolData = res.structuredContent();
            } else {
                Matcher idMatcher = EVENT_ID_PATTERN.matcher(trimmed);
                if (idMatcher.find()) {
                    toolName = "get_public_event";
                    long eventId = Long.parseLong(idMatcher.group(1));
                    McpClient.McpResult res = mcpClient.callTool(toolName, Map.of("eventId", eventId), null);
                    if (res.error()) {
                        return new AssistantReply(sessionId, "Événement introuvable ou non publié.", toolName, false);
                    }
                    toolData = res.structuredContent();
                } else if (DISCOVERY_INTENT.matcher(trimmed).find()) {
                    toolName = "search_public_events";
                    String lower = trimmed.toLowerCase(Locale.ROOT);
                    Map<String, Object> args = lower.contains("casablanca")
                            ? Map.of("venue", "Casablanca", "size", 5)
                            : Map.of("size", 5);
                    McpClient.McpResult res = mcpClient.callTool(toolName, args, null);
                    if (res.error()) {
                        return new AssistantReply(sessionId, "Le catalogue est momentanément indisponible.", toolName, false);
                    }
                    toolData = res.structuredContent();
                }
            }
        } catch (RestClientException ex) {
            return new AssistantReply(
                    sessionId,
                    "Les services TicketFlow sont momentanément indisponibles. Veuillez réessayer plus tard.",
                    toolName,
                    false);
        }

        String reply = llmProvider.synthesize(trimmed, toolName, toolData, history);
        contextStore.append(sessionId, "USER: " + trimmed);
        contextStore.append(sessionId, "ASSISTANT: " + reply);
        return new AssistantReply(sessionId, reply, toolName, false);
    }

    public void resetContext(String sessionId) {
        contextStore.reset(sessionId);
    }

    public record AssistantReply(String sessionId, String reply, String toolUsed, boolean blockedAction) {
    }
}
