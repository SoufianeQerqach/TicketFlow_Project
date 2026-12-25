package com.ticketflow.bookingservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.booking.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:resiliencetest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.cloud.openfeign.circuitbreaker.enabled=true",
        "spring.cloud.openfeign.circuitbreaker.group.enabled=true",
        "spring.cloud.openfeign.client.config.default.read-timeout=500",
        "ticketflow.resilience.event-service.wait-in-open-state=1s"})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ResilienceTest {

    private enum Mode { UP, DOWN, UNKNOWN_EVENT }

    private static volatile Mode mode = Mode.UP;
    private static final AtomicInteger REQUESTS_RECEIVED = new AtomicInteger();
    private static final HttpServer EVENT_SERVICE = startFakeEventService();

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void eventServiceUrl(DynamicPropertyRegistry registry) {
        registry.add("ticketflow.clients.event-service.url",
                () -> "http://localhost:" + EVENT_SERVICE.getAddress().getPort());
    }

    @BeforeEach
    void healthyEventService() {
        mode = Mode.UP;
        REQUESTS_RECEIVED.set(0);
    }

    @AfterAll
    static void stopFakeEventService() {
        EVENT_SERVICE.stop(0);
    }

    private static HttpServer startFakeEventService() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/api/v1/events/", ResilienceTest::handle);
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        REQUESTS_RECEIVED.incrementAndGet();
        String id = exchange.getRequestURI().getPath().substring("/api/v1/events/".length());
        switch (mode) {
            case UP -> reply(exchange, 200, event(id));
            case DOWN -> reply(exchange, 500, "{\"title\":\"Internal Server Error\",\"status\":500}");
            case UNKNOWN_EVENT -> reply(exchange, 404, "{\"title\":\"Not Found\",\"status\":404}");
        }
    }

    private static String event(String id) {
        return """
                {"id":%s,"title":"Jazz night","description":"Live","venue":"Casablanca",
                 "startsAt":"%s","price":150.00,"capacity":1000,"status":"PUBLISHED","createdAt":"%s"}
                """.formatted(id, Instant.now().plus(30, ChronoUnit.DAYS), Instant.now());
    }

    private static void reply(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        try {
            exchange.sendResponseHeaders(code, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally {
            exchange.close();
        }
    }

    private int book(long eventId) throws Exception {
        String body = "{\"eventId\":" + eventId + ",\"customerId\":42,\"quantity\":1}";
        return mockMvc.perform(post("/api/v1/bookings")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void anUnknownEventIsABusinessAnswerAndNeverOpensTheCircuit() throws Exception {
        mode = Mode.UNKNOWN_EVENT;
        for (int i = 0; i < 20; i++) {
            assertThat(book(1)).as("booking %d of an unknown event", i).isEqualTo(404);
        }
        assertThat(REQUESTS_RECEIVED.get()).as("every call reached event-service").isEqualTo(20);

        mode = Mode.UP;
        assertThat(book(2)).isEqualTo(201);
    }

    @Test
    void anOutageOpensTheCircuitAndTheServiceRecoversAfterwards() throws Exception {
        mode = Mode.DOWN;
        for (int i = 0; i < 5; i++) {
            assertThat(book(3)).as("failure %d", i).isEqualTo(503);
        }
        assertThat(REQUESTS_RECEIVED.get()).isEqualTo(5);

        for (int i = 0; i < 5; i++) {
            assertThat(book(3)).as("call %d with an open circuit", i).isEqualTo(503);
        }
        assertThat(REQUESTS_RECEIVED.get()).as("no request while the circuit is open").isEqualTo(5);

        mode = Mode.UP;
        Thread.sleep(1300);
        for (int i = 0; i < 3; i++) {
            assertThat(book(4)).as("test call %d", i).isEqualTo(201);
        }

        for (int i = 0; i < 5; i++) {
            assertThat(book(4)).as("booking %d after recovery", i).isEqualTo(201);
        }
    }
}
