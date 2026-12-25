package com.ticketflow.bookingservice;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ticketflow.bookingservice.clients.EventClient;
import com.ticketflow.bookingservice.clients.EventView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
        "ticketflow.booking.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
class BookingAuditTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EventClient eventClient;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void confirmAndCancelAreAuditedAndAuditEndpointIsAdminOnly() throws Exception {
        long eventId = 88001L;
        when(eventClient.get(eventId)).thenReturn(new EventView(
                eventId, "Audit Concert",
                Instant.now().plus(5, ChronoUnit.DAYS),
                new BigDecimal("100.00"), 50, "PUBLISHED"));

        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("client-7"));
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-7"));

        String created = mockMvc.perform(post("/api/v1/bookings")
                        .with(clientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":88001,\"customerId\":7,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number bookingId = JsonPath.read(created, "$.id");

        mockMvc.perform(post("/api/v1/bookings/{id}/confirm", bookingId)
                        .with(adminJwt)
                        .header("X-Correlation-Id", "corr-conf-7"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/bookings/audit").with(clientJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/bookings/audit").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("BOOKING_CONFIRMED"))
                .andExpect(jsonPath("$.content[0].actorSub").value("admin-7"))
                .andExpect(jsonPath("$.content[0].resourceType").value("BOOKING"))
                .andExpect(jsonPath("$.content[0].resourceId").value(String.valueOf(bookingId)))
                .andExpect(jsonPath("$.content[0].correlationId").value("corr-conf-7"));
    }
}
