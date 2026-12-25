package com.ticketflow.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "ticketflow.rate-limit.enabled=true",
                "ticketflow.rate-limit.max-requests=3",
                "ticketflow.rate-limit.window=1m"
        })
class RateLimitingTest {

    private static final HttpServer backend = startBackend();

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    private static HttpServer startBackend() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                byte[] body = "{\"content\":[]}".getBytes(StandardCharsets.UTF_8);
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
        registry.add("spring.cloud.discovery.client.simple.instances.event-service[0].uri", () -> url);
    }

    @AfterAll
    static void stopBackend() {
        backend.stop(0);
    }

    @Value("${local.server.port}")
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path, String forwardedFor) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
        if (forwardedFor != null) {
            builder.header("X-Forwarded-For", forwardedFor);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void enforcesRateLimitAndReturns429WithRetryAfterWhileExemptingHealth() throws Exception {
        String clientIp = "203.0.113.42";

        HttpResponse<String> r1 = get("/api/v1/events", clientIp);
        HttpResponse<String> r2 = get("/api/v1/events", clientIp);
        HttpResponse<String> r3 = get("/api/v1/events", clientIp);
        HttpResponse<String> r4 = get("/api/v1/events", clientIp);

        assertThat(r1.statusCode()).isEqualTo(200);
        assertThat(r1.headers().firstValue("X-RateLimit-Limit")).contains("3");
        assertThat(r1.headers().firstValue("X-RateLimit-Remaining")).contains("2");
        assertThat(r2.statusCode()).isEqualTo(200);
        assertThat(r3.statusCode()).isEqualTo(200);
        assertThat(r3.headers().firstValue("X-RateLimit-Remaining")).contains("0");

        assertThat(r4.statusCode()).isEqualTo(429);
        assertThat(r4.headers().firstValue("Retry-After")).isPresent();
        assertThat(r4.body()).contains("Rate limit exceeded");

        // Actuator health must never be throttled
        assertThat(get("/actuator/health", clientIp).statusCode()).isEqualTo(200);
    }
}
