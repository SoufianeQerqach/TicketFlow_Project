package com.ticketflow.aiassistant.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.Map;

/**
 * Outbound Telegram Bot API adapter (§6.2).
 * When no TELEGRAM_BOT_TOKEN is configured (local dev/CI), logs the outgoing message safely.
 */
@Component
public class TelegramBotClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotClient.class);

    private final String botToken;
    private final RestClient restClient;

    public TelegramBotClient(
            @Value("${ticketflow.telegram.bot-token:}") String botToken,
            @Value("${ticketflow.telegram.api-base-url:https://api.telegram.org}") String apiBaseUrl) {
        this.botToken = botToken == null ? "" : botToken.trim();
        this.restClient = RestClient.builder().baseUrl(apiBaseUrl).build();
    }

    public void sendMessage(String chatId, String text) {
        if (botToken.isBlank()) {
            log.info("TELEGRAM [demo-mode] sendMessage chatId={} length={}", chatId, text.length());
            return;
        }
        try {
            restClient.post()
                    .uri("/bot{token}/sendMessage", botToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", chatId, "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Failed to deliver Telegram reply to chatId={}: {}", chatId, ex.getMessage());
        }
    }
}
