package com.ticketflow.mcpserver;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.mcpserver.client.BackendApiClient;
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
class McpToolServerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean BackendApiClient backend;

    @Test
    void rejectsMissingOrInvalidServiceToken() throws Exception {
        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listsExactlyFourAllowlistedToolsAndBlocksUnknownTools() throws Exception {
        mockMvc.perform(post("/mcp")
                        .header("X-MCP-Service-Token", "dev-mcp-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools.length()").value(4));

        // Attempting a mutating/non-allowlisted tool is rejected (FR-018)
        mockMvc.perform(post("/mcp")
                        .header("X-MCP-Service-Token", "dev-mcp-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"cancel_booking\",\"arguments\":{\"bookingId\":1}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32601));
    }

    @Test
    void executesPublicSearchAndRequiresAuthForPersonalBookings() throws Exception {
        when(backend.searchPublicEvents(eq("jazz"), eq(null), eq(null), anyInt(), anyInt()))
                .thenReturn(Map.of("content", List.of(Map.of("id", 1, "title", "Jazz Night"))));

        mockMvc.perform(post("/mcp")
                        .header("X-MCP-Service-Token", "dev-mcp-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"search_public_events\",\"arguments\":{\"q\":\"jazz\"}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(false))
                .andExpect(jsonPath("$.result.structuredContent.content[0].title").value("Jazz Night"));

        // Personal tool without user JWT fails cleanly
        mockMvc.perform(post("/mcp")
                        .header("X-MCP-Service-Token", "dev-mcp-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"get_my_bookings\",\"arguments\":{}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(true));
    }
}
