package com.ticketflow.aiassistant.mcp;

import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Client calling the internal MCP Tool Server over Streamable HTTP JSON-RPC 2.0 (§6.2).
 */
@Component
public class McpClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient client;
    private final String serviceToken;

    public McpClient(
            @Value("${ticketflow.mcp.url:http://mcp-tool-server:8087}") String mcpUrl,
            @Value("${ticketflow.mcp.service-token:dev-mcp-secret}") String serviceToken) {
        this.client = RestClient.builder().baseUrl(mcpUrl).build();
        this.serviceToken = serviceToken;
    }

    @SuppressWarnings("unchecked")
    public McpResult callTool(String toolName, Map<String, Object> arguments, String userBearerToken) {
        Map<String, Object> payload = Map.of(
                "jsonrpc", "2.0",
                "id", UUID.randomUUID().toString(),
                "method", "tools/call",
                "params", Map.of(
                        "name", toolName,
                        "arguments", arguments == null ? Map.of() : arguments));

        RestClient.RequestBodySpec req = client.post()
                .uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-MCP-Service-Token", serviceToken);
        if (userBearerToken != null && !userBearerToken.isBlank()) {
            req = req.header(HttpHeaders.AUTHORIZATION, "Bearer " + userBearerToken);
        }

        Map<String, Object> response = req.body(payload).retrieve().body(MAP_TYPE);
        if (response == null) {
            return new McpResult(true, "Empty MCP response", null);
        }
        if (response.get("error") instanceof Map<?, ?> err) {
            return new McpResult(true, String.valueOf(err.get("message")), null);
        }
        if (response.get("result") instanceof Map<?, ?> result) {
            boolean isError = Boolean.TRUE.equals(result.get("isError"));
            Object structured = result.get("structuredContent");
            String text = extractText(result.get("content"));
            return new McpResult(isError, text, structured);
        }
        return new McpResult(true, "Unexpected MCP response format", null);
    }

    private static String extractText(Object content) {
        if (content instanceof java.util.List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> item) {
            Object t = item.get("text");
            return t == null ? "" : String.valueOf(t);
        }
        return "";
    }

    public record McpResult(boolean error, String message, Object structuredContent) {
    }
}
