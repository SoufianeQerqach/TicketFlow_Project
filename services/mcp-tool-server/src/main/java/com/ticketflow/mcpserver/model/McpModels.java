package com.ticketflow.mcpserver.model;

import java.util.List;
import java.util.Map;

public final class McpModels {

    private McpModels() {
    }

    public record JsonRpcRequest(
            String jsonrpc,
            Object id,
            String method,
            Map<String, Object> params
    ) {
    }

    public record JsonRpcError(int code, String message) {
    }

    public record JsonRpcResponse(
            String jsonrpc,
            Object id,
            Object result,
            JsonRpcError error
    ) {
        public static JsonRpcResponse ok(Object id, Object result) {
            return new JsonRpcResponse("2.0", id, result, null);
        }

        public static JsonRpcResponse error(Object id, int code, String message) {
            return new JsonRpcResponse("2.0", id, null, new JsonRpcError(code, message));
        }
    }

    public record ToolDescriptor(
            String name,
            String description,
            Map<String, Object> inputSchema
    ) {
    }

    public record ToolCallResult(
            boolean isError,
            List<Map<String, Object>> content,
            Object structuredContent
    ) {
        public static ToolCallResult success(String summary, Object structured) {
            return new ToolCallResult(false, List.of(Map.of("type", "text", "text", summary)), structured);
        }

        public static ToolCallResult failure(String message) {
            return new ToolCallResult(true, List.of(Map.of("type", "text", "text", message)), null);
        }
    }
}
