package com.ticketflow.aiassistant;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.aiassistant.mcp.McpClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class TelegramWebhookTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean McpClient mcpClient;

    @Test
    void rejectsInvalidSecretToken() throws Exception {
        mockMvc.perform(post("/webhooks/telegram")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"update_id\":100,\"message\":{\"chat\":{\"id\":1},\"text\":\"bonjour\"}}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void processesValidUpdateDeduplicatesReplayAndSupportsCommands() throws Exception {
        when(mcpClient.callTool(eq("search_public_events"), anyMap(), isNull()))
                .thenReturn(new McpClient.McpResult(false, "ok",
                        Map.of("content", List.of(Map.of("id", 3, "title", "Mawazine", "venue", "Rabat", "price", 100)))));

        String payload = "{\"update_id\":2001,\"message\":{\"chat\":{\"id\":555},\"text\":\"Quels événements ?\"}}";

        mockMvc.perform(post("/webhooks/telegram")
                        .header("X-Telegram-Bot-Api-Secret-Token", "dev-telegram-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("Mawazine")));

        // Duplicate update_id is safely ignored (FR-019)
        mockMvc.perform(post("/webhooks/telegram")
                        .header("X-Telegram-Bot-Api-Secret-Token", "dev-telegram-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE_IGNORED"));

        // Non-text update returns controlled fallback
        mockMvc.perform(post("/webhooks/telegram")
                        .header("X-Telegram-Bot-Api-Secret-Token", "dev-telegram-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"update_id\":2002,\"message\":{\"chat\":{\"id\":555}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNSUPPORTED_CONTENT"));

        // /reset command clears session context
        mockMvc.perform(post("/webhooks/telegram")
                        .header("X-Telegram-Bot-Api-Secret-Token", "dev-telegram-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"update_id\":2003,\"message\":{\"chat\":{\"id\":555},\"text\":\"/reset\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONTEXT_RESET"));

        // /link command validates format
        mockMvc.perform(post("/webhooks/telegram")
                        .header("X-Telegram-Bot-Api-Secret-Token", "dev-telegram-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"update_id\":2004,\"message\":{\"chat\":{\"id\":555},\"text\":\"/link TF-AB12-CD34\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LINK_REQUESTED"));
    }
}
