package com.ticketflow.mcpserver.client;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Minimal REST client invoking internal TicketFlow business APIs (§6.2, §7.4).
 * The LLM never gets direct network access to business services or databases.
 */
@Component
public class BackendApiClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient eventClient;
    private final RestClient bookingClient;

    public BackendApiClient(
            @Value("${ticketflow.upstream.event-service-url:http://event-service:8082}") String eventServiceUrl,
            @Value("${ticketflow.upstream.booking-service-url:http://booking-service:8083}") String bookingServiceUrl) {
        this.eventClient = RestClient.builder().baseUrl(eventServiceUrl).build();
        this.bookingClient = RestClient.builder().baseUrl(bookingServiceUrl).build();
    }

    public Map<String, Object> searchPublicEvents(String q, String venue, String category, int page, int size) {
        String uri = UriComponentsBuilder.fromPath("/api/v1/events")
                .queryParam("page", Math.max(0, page))
                .queryParam("size", Math.min(20, Math.max(1, size)))
                .queryParamIfPresent("q", optNonBlank(q))
                .queryParamIfPresent("venue", optNonBlank(venue))
                .queryParamIfPresent("category", optNonBlank(category))
                .toUriString();
        return eventClient.get().uri(uri).retrieve().body(MAP_TYPE);
    }

    public Map<String, Object> getPublicEvent(long eventId) {
        return eventClient.get().uri("/api/v1/events/{id}", eventId).retrieve().body(MAP_TYPE);
    }

    public Map<String, Object> getMyBookings(String bearerToken, int page, int size) {
        String uri = UriComponentsBuilder.fromPath("/api/v1/me/bookings")
                .queryParam("page", Math.max(0, page))
                .queryParam("size", Math.min(20, Math.max(1, size)))
                .toUriString();
        return bookingClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .retrieve()
                .body(MAP_TYPE);
    }

    public Map<String, Object> getBookingStatus(String bearerToken, long bookingId) {
        return bookingClient.get()
                .uri("/api/v1/bookings/{id}", bookingId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .retrieve()
                .body(MAP_TYPE);
    }

    private static java.util.Optional<String> optNonBlank(String value) {
        return (value == null || value.isBlank()) ? java.util.Optional.empty() : java.util.Optional.of(value.trim());
    }
}
