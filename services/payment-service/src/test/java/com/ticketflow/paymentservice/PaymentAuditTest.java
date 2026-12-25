package com.ticketflow.paymentservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ticketflow.paymentservice.audit.AuditLogRepo;
import com.ticketflow.paymentservice.events.BookingEventHandler;
import com.ticketflow.paymentservice.repos.PaymentAttemptRepo;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
class PaymentAuditTest {

    @Autowired MockMvc mockMvc;
    @Autowired BookingEventHandler handler;
    @Autowired PaymentAttemptRepo payments;
    @Autowired AuditLogRepo auditLogs;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void refundIsAuditedAndAuditEndpointIsAdminOnly() throws Exception {
        long bookingId = 99001L;
        String event = """
                {"eventId":"%s","eventType":"BookingCreated","schemaVersion":"1.0","occurredAt":"2030-01-01T10:00:00Z",
                 "aggregateId":"booking-%d","correlationId":"corr-init",
                 "payload":{"bookingId":%d,"eventId":9,"customerId":42,"quantity":1,"totalPrice":150.00,"status":"PENDING","timestamp":"2030-01-01T10:00:00Z"}}
                """.formatted(UUID.randomUUID(), bookingId, bookingId);
        handler.handleBookingCreated(event);
        Long paymentId = payments.findByBookingId(bookingId).orElseThrow().getId();

        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("client-42"));
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-99"));

        mockMvc.perform(post("/api/v1/payments/{id}/simulate", paymentId)
                        .with(clientJwt)
                        .header("X-Correlation-Id", "corr-sim-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenario\":\"SUCCESS\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/payments/{id}/refund", paymentId)
                        .with(adminJwt)
                        .header("X-Correlation-Id", "corr-ref-1"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/payments/audit").with(clientJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/payments/audit").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("PAYMENT_REFUNDED"))
                .andExpect(jsonPath("$.content[0].actorSub").value("admin-99"))
                .andExpect(jsonPath("$.content[0].resourceType").value("PAYMENT"))
                .andExpect(jsonPath("$.content[0].resourceId").value(String.valueOf(paymentId)))
                .andExpect(jsonPath("$.content[0].correlationId").value("corr-ref-1"));
    }
}
