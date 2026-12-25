package com.ticketflow.mcpserver.web;

import com.ticketflow.mcpserver.model.McpModels.JsonRpcRequest;
import com.ticketflow.mcpserver.model.McpModels.JsonRpcResponse;
import com.ticketflow.mcpserver.model.McpModels.ToolCallResult;
import com.ticketflow.mcpserver.tools.McpToolRegistry;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MCP Streamable HTTP JSON-RPC 2.0 endpoint (§6.1, §7.4).
 * Protected by an internal service token (X-MCP-Service-Token); not exposed externally via Gateway.
 */
@RestController
@RequestMapping("/mcp")
public class McpController {

    public static final String SERVICE_TOKEN_HEADER = "X-MCP-Service-Token";

    private final McpToolRegistry registry;
    private final String expectedServiceToken;

    public McpController(
            McpToolRegistry registry,
            @Value("${ticketflow.mcp.service-token:dev-mcp-secret}") String expectedServiceToken) {
        this.registry = registry;
        this.expectedServiceToken = expectedServiceToken;
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public ResponseEntity<JsonRpcResponse> handle(
            @RequestHeader(name = SERVICE_TOKEN_HEADER, required = false) String serviceToken,
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody JsonRpcRequest request) {
        if (serviceToken == null || !expectedServiceToken.equals(serviceToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(JsonRpcResponse.error(request != null ? request.id() : null, -32001, "Invalid MCP service token"));
        }
        if (request == null || request.method() == null) {
            return ResponseEntity.badRequest()
                    .body(JsonRpcResponse.error(null, -32600, "Invalid JSON-RPC request"));
        }

        String bearer = extractBearer(authorization);
        return switch (request.method()) {
            case "initialize" -> ResponseEntity.ok(JsonRpcResponse.ok(request.id(), Map.of(
                    "protocolVersion", "2025-03-26",
                    "serverInfo", Map.of("name", "ticketflow-mcp-tool-server", "version", "1.0.0"),
                    "capabilities", Map.of("tools", Map.of("listChanged", false)))));
            case "tools/list" -> ResponseEntity.ok(JsonRpcResponse.ok(request.id(), Map.of(
                    "tools", registry.listTools())));
            case "tools/call" -> {
                Map<String, Object> params = request.params() == null ? Map.of() : request.params();
                String toolName = params.get("name") == null ? null : String.valueOf(params.get("name"));
                if (toolName == null || !registry.isAllowed(toolName)) {
                    yield ResponseEntity.ok(JsonRpcResponse.error(
                            request.id(), -32601, "Tool not allowlisted: " + toolName));
                }
                Map<String, Object> arguments = params.get("arguments") instanceof Map<?, ?> m
                        ? (Map<String, Object>) m
                        : Map.of();
                ToolCallResult result = registry.invoke(toolName, arguments, bearer);
                yield ResponseEntity.ok(JsonRpcResponse.ok(request.id(), result));
            }
            default -> ResponseEntity.ok(JsonRpcResponse.error(
                    request.id(), -32601, "Unsupported MCP method: " + request.method()));
        };
    }

    private static String extractBearer(String authorization) {
        if (authorization == null) return null;
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        return null;
    }
}
