package com.ticketflow.apigateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "eureka.client.enabled=false")
class GatewayRoutingTest {

    private static final AtomicReference<String> lastBackendPath = new AtomicReference<>();
    private static final AtomicReference<String> lastCorrelationHeader = new AtomicReference<>();
    private static final HttpServer backend = startBackend();

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    private static HttpServer startBackend() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                lastBackendPath.set(exchange.getRequestURI().getPath());
                lastCorrelationHeader.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
                byte[] body = "{\"id\":1,\"firstName\":\"Sara\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void backendUrl(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + backend.getAddress().getPort();
        registry.add("spring.cloud.discovery.client.simple.instances.customer-service[0].uri", () -> url);
        registry.add("spring.cloud.discovery.client.simple.instances.event-service[0].uri", () -> url);
        registry.add("spring.cloud.discovery.client.simple.instances.booking-service[0].uri", () -> url);
        registry.add("spring.cloud.discovery.client.simple.instances.payment-service[0].uri", () -> url);
        registry.add("spring.cloud.discovery.client.simple.instances.ticket-service[0].uri", () -> url);
        registry.add("spring.cloud.discovery.client.simple.instances.notification-service[0].uri", () -> url);
    }

    @BeforeEach
    void stubJwtDecoder() {
        when(jwtDecoder.decode(anyString())).thenAnswer(inv -> {
            String token = inv.getArgument(0);
            List<String> roles = switch (token) {
                case "admin-token" -> List.of("ADMIN");
                case "organizer-token" -> List.of("ORGANIZER");
                default -> List.of("CLIENT");
            };
            Jwt jwt = Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject("sub-" + token)
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .claim("realm_access", Map.of("roles", roles))
                    .build();
            return Mono.just(jwt);
        });
    }

    @AfterAll
    static void stopBackend() {
        backend.stop(0);
    }

    @Value("${local.server.port}")
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path) throws Exception {
        return get(path, null);
    }

    private HttpResponse<String> get(String path, String bearerToken) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void publicCatalogAndVerifyAreAccessibleWithoutToken() throws Exception {
        assertThat(get("/api/v1/events").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/tickets/verify/abc").statusCode()).isEqualTo(200);
    }

    @Test
    void protectedRoutesRejectAnonymousRequestsAndWrongRoles() throws Exception {
        assertThat(get("/api/v1/customers/1").statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/bookings").statusCode()).isEqualTo(401);

        // CLIENT cannot list all bookings (ADMIN only) or read admin events (ORGANIZER/ADMIN)
        assertThat(get("/api/v1/bookings", "client-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/events", "client-token").statusCode()).isEqualTo(403);

        // ORGANIZER can read admin events, ADMIN can list bookings
        assertThat(get("/api/v1/admin/events", "organizer-token").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/bookings", "admin-token").statusCode()).isEqualTo(200);

        // Audit endpoints are strictly ADMIN-only (FR-020)
        assertThat(get("/api/v1/admin/audit", "organizer-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/bookings/audit", "organizer-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/payments/audit", "organizer-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/audit", "admin-token").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/bookings/audit", "admin-token").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/payments/audit", "admin-token").statusCode()).isEqualTo(200);

        // Business reports (FR-023): global summary is ADMIN-only, event reports allow ORGANIZER/ADMIN
        assertThat(get("/api/v1/admin/reports/summary", "client-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/reports/summary", "organizer-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/reports/summary", "admin-token").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/reports/events/1", "client-token").statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/reports/events/1", "organizer-token").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/reports/events/1", "admin-token").statusCode()).isEqualTo(200);
    }

    @Test
    void forwardsVersionedRoutesAndPropagatesCorrelationIdForAuthenticatedUser() throws Exception {
        HttpResponse<String> response = get("/api/v1/customers/1", "client-token");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("Sara");
        assertThat(lastBackendPath.get()).isEqualTo("/api/v1/customers/1");
        assertThat(response.headers().firstValue("X-Correlation-Id")).isPresent();
        assertThat(lastCorrelationHeader.get())
                .isEqualTo(response.headers().firstValue("X-Correlation-Id").orElseThrow());

        assertThat(get("/api/v1/payments/1", "client-token").statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("X-Served-By")).contains("api-gateway");
    }

    @Test
    void internalNotificationServiceAndUnmappedPathsAreNotExposed() throws Exception {
        assertThat(get("/api/v1/notifications", "admin-token").statusCode()).isEqualTo(404);
        assertThat(get("/api/unknown", "admin-token").statusCode()).isEqualTo(404);
        assertThat(get("/customer-service/api/v1/customers", "admin-token").statusCode()).isEqualTo(404);
    }

    @Test
    void healthEndpointIsUp() throws Exception {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("UP");
    }
}
