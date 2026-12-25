package com.ticketflow.aiassistant;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class AiAssistantTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean McpClient mcpClient;

    @Test
    void blocksTransactionalMutationsUnderFR018() throws Exception {
        mockMvc.perform(post("/api/v1/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"sess-1\",\"message\":\"Je veux réserver 2 billets et payer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedAction").value(true))
                .andExpect(jsonPath("$.toolUsed").doesNotExist());
    }

    @Test
    void searchesPublicEventsViaMcpAndAllowsContextReset() throws Exception {
        when(mcpClient.callTool(eq("search_public_events"), anyMap(), isNull()))
                .thenReturn(new McpClient.McpResult(false, "ok",
                        Map.of("content", List.of(Map.of("id", 10, "title", "Gnaoua Festival", "venue", "Essaouira", "price", 200)))));

        mockMvc.perform(post("/api/v1/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"sess-2\",\"message\":\"Quels concerts sont disponibles ?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedAction").value(false))
                .andExpect(jsonPath("$.toolUsed").value("search_public_events"))
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("Gnaoua Festival")));

        // FR-024 context reset
        mockMvc.perform(delete("/api/v1/assistant/context/sess-2"))
                .andExpect(status().isNoContent());
    }

    @Test
    void refusesPersonalBookingsWithoutLinkedAuthToken() throws Exception {
        mockMvc.perform(post("/api/v1/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"sess-3\",\"message\":\"Montre mes réservations\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolUsed").doesNotExist())
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("lier votre compte")));
    }
}
