package com.ticketflow.apigateway.filters;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Edge rate limiting at the API Gateway (§6.1): fixed-window per-client throttling with
 * standard X-RateLimit-* and Retry-After headers. Actuator endpoints are exempt.
 */
@Component
public class RateLimitingGlobalFilter implements GlobalFilter, Ordered {

    public static final String LIMIT_HEADER = "X-RateLimit-Limit";
    public static final String REMAINING_HEADER = "X-RateLimit-Remaining";
    private static final int MAX_TRACKED_CLIENTS = 10_000;
    private static final byte[] TOO_MANY_REQUESTS_BODY =
            "{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Please retry later.\"}"
                    .getBytes(StandardCharsets.UTF_8);

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMillis;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitingGlobalFilter(
            @Value("${ticketflow.rate-limit.enabled:true}") boolean enabled,
            @Value("${ticketflow.rate-limit.max-requests:120}") int maxRequests,
            @Value("${ticketflow.rate-limit.window:1m}") Duration window) {
        this.enabled = enabled;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMillis = Math.max(1_000L, window.toMillis());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getPath();
        if (path != null && path.startsWith("/actuator/")) {
            return chain.filter(exchange);
        }

        long now = Instant.now().toEpochMilli();
        if (counters.size() > MAX_TRACKED_CLIENTS) {
            counters.entrySet().removeIf(e -> now - e.getValue().windowStartMillis >= windowMillis);
        }

        String clientKey = resolveClientKey(exchange.getRequest());
        WindowCounter counter = counters.compute(clientKey, (k, existing) -> {
            if (existing == null || now - existing.windowStartMillis >= windowMillis) {
                return new WindowCounter(now);
            }
            return existing;
        });

        int count = counter.count.incrementAndGet();
        int remaining = Math.max(0, maxRequests - count);
        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set(LIMIT_HEADER, String.valueOf(maxRequests));
        response.getHeaders().set(REMAINING_HEADER, String.valueOf(remaining));

        if (count > maxRequests) {
            long retryAfterSeconds = Math.max(1L,
                    (windowMillis - (now - counter.windowStartMillis) + 999L) / 1000L);
            response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            response.getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            DataBuffer buffer = response.bufferFactory().wrap(TOO_MANY_REQUESTS_BODY);
            return response.writeWith(Mono.just(buffer));
        }

        return chain.filter(exchange);
    }

    private static String resolveClientKey(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return "unknown";
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private static final class WindowCounter {
        final long windowStartMillis;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long windowStartMillis) {
            this.windowStartMillis = windowStartMillis;
        }
    }
}
