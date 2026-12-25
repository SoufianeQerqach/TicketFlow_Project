package com.ticketflow.mcpserver.tools;

import com.ticketflow.mcpserver.client.BackendApiClient;
import com.ticketflow.mcpserver.model.McpModels.ToolCallResult;
import com.ticketflow.mcpserver.model.McpModels.ToolDescriptor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Strictly allowlisted read-only MCP tool catalog (§7.4, FR-015, FR-016, FR-018).
 * No booking creation, payment, cancellation or admin mutation tool is exposed here.
 */
@Service
public class McpToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(McpToolRegistry.class);

    public static final String TOOL_SEARCH_PUBLIC_EVENTS = "search_public_events";
    public static final String TOOL_GET_PUBLIC_EVENT = "get_public_event";
    public static final String TOOL_GET_MY_BOOKINGS = "get_my_bookings";
    public static final String TOOL_GET_BOOKING_STATUS = "get_booking_status";

    private final BackendApiClient backend;

    public McpToolRegistry(BackendApiClient backend) {
        this.backend = backend;
    }

    public List<ToolDescriptor> listTools() {
        return List.of(
                new ToolDescriptor(
                        TOOL_SEARCH_PUBLIC_EVENTS,
                        "Search published public events with optional filters (q, venue, category, page, size).",
                        Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "q", Map.of("type", "string"),
                                        "venue", Map.of("type", "string"),
                                        "category", Map.of("type", "string"),
                                        "page", Map.of("type", "integer", "minimum", 0),
                                        "size", Map.of("type", "integer", "minimum", 1, "maximum", 20)))),
                new ToolDescriptor(
                        TOOL_GET_PUBLIC_EVENT,
                        "Fetch public details of a single published event by eventId.",
                        Map.of(
                                "type", "object",
                                "required", List.of("eventId"),
                                "properties", Map.of("eventId", Map.of("type", "integer", "minimum", 1)))),
                new ToolDescriptor(
                        TOOL_GET_MY_BOOKINGS,
                        "List bookings belonging to the verified authenticated user (requires linked user JWT).",
                        Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "page", Map.of("type", "integer", "minimum", 0),
                                        "size", Map.of("type", "integer", "minimum", 1, "maximum", 20)))),
                new ToolDescriptor(
                        TOOL_GET_BOOKING_STATUS,
                        "Check minimal status of a specific booking owned by the authenticated user.",
                        Map.of(
                                "type", "object",
                                "required", List.of("bookingId"),
                                "properties", Map.of("bookingId", Map.of("type", "integer", "minimum", 1)))));
    }

    public boolean isAllowed(String toolName) {
        return TOOL_SEARCH_PUBLIC_EVENTS.equals(toolName)
                || TOOL_GET_PUBLIC_EVENT.equals(toolName)
                || TOOL_GET_MY_BOOKINGS.equals(toolName)
                || TOOL_GET_BOOKING_STATUS.equals(toolName);
    }

    public ToolCallResult invoke(String toolName, Map<String, Object> args, String userBearerToken) {
        Map<String, Object> safeArgs = args == null ? Map.of() : args;
        log.info("MCP tool call tool={} authenticated={}", toolName, userBearerToken != null && !userBearerToken.isBlank());
        try {
            return switch (toolName) {
                case TOOL_SEARCH_PUBLIC_EVENTS -> handleSearchPublicEvents(safeArgs);
                case TOOL_GET_PUBLIC_EVENT -> handleGetPublicEvent(safeArgs);
                case TOOL_GET_MY_BOOKINGS -> handleGetMyBookings(safeArgs, userBearerToken);
                case TOOL_GET_BOOKING_STATUS -> handleGetBookingStatus(safeArgs, userBearerToken);
                default -> ToolCallResult.failure("Tool not allowed: " + toolName);
            };
        } catch (IllegalArgumentException ex) {
            return ToolCallResult.failure(ex.getMessage());
        } catch (RestClientException ex) {
            return ToolCallResult.failure("Upstream business service is currently unavailable.");
        }
    }

    private ToolCallResult handleSearchPublicEvents(Map<String, Object> args) {
        String q = asString(args.get("q"));
        String venue = asString(args.get("venue"));
        String category = asString(args.get("category"));
        int page = asInt(args.get("page"), 0);
        int size = asInt(args.get("size"), 10);
        Map<String, Object> result = backend.searchPublicEvents(q, venue, category, page, size);
        return ToolCallResult.success("Public events retrieved.", result);
    }

    private ToolCallResult handleGetPublicEvent(Map<String, Object> args) {
        long eventId = requirePositiveLong(args.get("eventId"), "eventId");
        Map<String, Object> event = backend.getPublicEvent(eventId);
        return ToolCallResult.success("Public event details retrieved.", event);
    }

    private ToolCallResult handleGetMyBookings(Map<String, Object> args, String userBearerToken) {
        if (userBearerToken == null || userBearerToken.isBlank()) {
            return ToolCallResult.failure("Authentication required: link your TicketFlow account first.");
        }
        // Strictly ignore any customerId passed by the model (§7.4)
        int page = asInt(args.get("page"), 0);
        int size = asInt(args.get("size"), 10);
        Map<String, Object> bookings = backend.getMyBookings(userBearerToken, page, size);
        return ToolCallResult.success("Personal bookings retrieved.", bookings);
    }

    private ToolCallResult handleGetBookingStatus(Map<String, Object> args, String userBearerToken) {
        if (userBearerToken == null || userBearerToken.isBlank()) {
            return ToolCallResult.failure("Authentication required: link your TicketFlow account first.");
        }
        long bookingId = requirePositiveLong(args.get("bookingId"), "bookingId");
        Map<String, Object> full = backend.getBookingStatus(userBearerToken, bookingId);
        // Filter to minimal fields without leaking personal attributes (§7.4)
        Map<String, Object> minimal = new LinkedHashMap<>();
        for (String key : List.of("id", "eventId", "eventTitle", "quantity", "totalPrice", "status", "expiresAt", "confirmedAt")) {
            if (full != null && full.containsKey(key)) {
                minimal.put(key, full.get(key));
            }
        }
        return ToolCallResult.success("Booking status retrieved.", minimal);
    }

    private static String asString(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static int asInt(Object v, int defaultVal) {
        if (v == null) return defaultVal;
        if (v instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid integer parameter: " + v);
        }
    }

    private static long requirePositiveLong(Object v, String field) {
        if (v == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        long parsed;
        if (v instanceof Number n) {
            parsed = n.longValue();
        } else {
            try {
                parsed = Long.parseLong(String.valueOf(v));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(field + " must be a positive integer");
            }
        }
        if (parsed <= 0) {
            throw new IllegalArgumentException(field + " must be a positive integer");
        }
        return parsed;
    }
}
