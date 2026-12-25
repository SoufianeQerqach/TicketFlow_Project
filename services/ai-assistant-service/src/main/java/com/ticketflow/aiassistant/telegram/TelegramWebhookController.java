package com.ticketflow.aiassistant.telegram;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ticketflow.aiassistant.service.AssistantOrchestrator;
import com.ticketflow.aiassistant.service.AssistantOrchestrator.AssistantReply;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Telegram Bot webhook endpoint (FR-017, FR-019, §7.2).
 * Validates Telegram secret header, deduplicates updates, handles unsupported/long messages,
 * supports /reset and /link <CODE>, and delegates questions to AssistantOrchestrator.
 */
@RestController
@RequestMapping("/webhooks/telegram")
public class TelegramWebhookController {

    public static final String SECRET_HEADER = "X-Telegram-Bot-Api-Secret-Token";
    private static final int MAX_PROCESSED_UPDATES = 5_000;
    private static final Pattern LINK_CODE_PATTERN = Pattern.compile("^TF-[A-Z0-9]{4}-[A-Z0-9]{4}$");

    private final AssistantOrchestrator orchestrator;
    private final TelegramBotClient botClient;
    private final String expectedSecret;
    private final Set<Long> processedUpdateIds = ConcurrentHashMap.newKeySet();

    public TelegramWebhookController(
            AssistantOrchestrator orchestrator,
            TelegramBotClient botClient,
            @Value("${ticketflow.telegram.webhook-secret:dev-telegram-secret}") String expectedSecret) {
        this.orchestrator = orchestrator;
        this.botClient = botClient;
        this.expectedSecret = expectedSecret;
    }

    @PostMapping
    public ResponseEntity<WebhookAck> onUpdate(
            @RequestHeader(name = SECRET_HEADER, required = false) String secret,
            @RequestBody(required = false) TelegramUpdate update) {
        if (secret == null || !expectedSecret.equals(secret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new WebhookAck("UNAUTHORIZED", null));
        }
        if (update == null || update.updateId() == null) {
            return ResponseEntity.badRequest()
                    .body(new WebhookAck("INVALID_PAYLOAD", null));
        }

        if (processedUpdateIds.size() > MAX_PROCESSED_UPDATES) {
            processedUpdateIds.clear();
        }
        if (!processedUpdateIds.add(update.updateId())) {
            return ResponseEntity.ok(new WebhookAck("DUPLICATE_IGNORED", null));
        }

        if (update.message() == null || update.message().chat() == null || update.message().chat().id() == null) {
            return ResponseEntity.ok(new WebhookAck("IGNORED_NO_MESSAGE", null));
        }

        String chatId = String.valueOf(update.message().chat().id());
        String sessionId = "tg-" + chatId;
        String text = update.message().text();

        if (text == null || text.isBlank()) {
            String fallback = "Je prends uniquement en charge les messages texte pour le moment.";
            botClient.sendMessage(chatId, fallback);
            return ResponseEntity.ok(new WebhookAck("UNSUPPORTED_CONTENT", fallback));
        }

        String trimmed = text.trim();
        if (trimmed.equalsIgnoreCase("/reset")) {
            orchestrator.resetContext(sessionId);
            String msg = "Votre contexte de conversation temporaire a été réinitialisé.";
            botClient.sendMessage(chatId, msg);
            return ResponseEntity.ok(new WebhookAck("CONTEXT_RESET", msg));
        }

        if (trimmed.toLowerCase().startsWith("/link")) {
            String[] parts = trimmed.split("\\s+");
            if (parts.length == 2 && LINK_CODE_PATTERN.matcher(parts[1].toUpperCase()).matches()) {
                String msg = "Code de liaison " + parts[1].toUpperCase()
                        + " reçu. La vérification côté TicketFlow est requise pour activer l'accès personnel (FR-017).";
                botClient.sendMessage(chatId, msg);
                return ResponseEntity.ok(new WebhookAck("LINK_REQUESTED", msg));
            }
            String msg = "Format attendu : /link TF-XXXX-XXXX (code généré depuis votre espace client TicketFlow).";
            botClient.sendMessage(chatId, msg);
            return ResponseEntity.ok(new WebhookAck("INVALID_LINK_FORMAT", msg));
        }

        AssistantReply reply = orchestrator.handle(sessionId, trimmed, null);
        botClient.sendMessage(chatId, reply.reply());
        return ResponseEntity.ok(new WebhookAck("PROCESSED", reply.reply()));
    }

    public record TelegramUpdate(
            @JsonProperty("update_id") Long updateId,
            TelegramMessage message) {
    }

    public record TelegramMessage(
            TelegramChat chat,
            String text) {
    }

    public record TelegramChat(Long id) {
    }

    public record WebhookAck(String status, String reply) {
    }
}
