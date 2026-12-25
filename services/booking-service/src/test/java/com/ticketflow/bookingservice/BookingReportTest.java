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
class BookingReportTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EventClient eventClient;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void eventAndGlobalReportsAggregateBookingsAndEnforceRoles() throws Exception {
        long eventId = 77001L;
        when(eventClient.get(eventId)).thenReturn(new EventView(
                eventId, "Festival Report",
                Instant.now().plus(10, ChronoUnit.DAYS),
                new BigDecimal("120.00"), 10, "PUBLISHED"));

        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("client-rep"));
        var organizerJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"))
                .jwt(j -> j.subject("org-rep"));
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-rep"));

        // Booking 1: 3 seats -> CONFIRMED (revenue = 360.00)
        String b1 = mockMvc.perform(post("/api/v1/bookings")
                        .with(clientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":77001,\"customerId\":10,\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number b1Id = JsonPath.read(b1, "$.id");
        mockMvc.perform(post("/api/v1/bookings/{id}/confirm", b1Id).with(adminJwt))
                .andExpect(status().isOk());

        // Booking 2: 2 seats -> PENDING (held = 5/10 = 50%)
        mockMvc.perform(post("/api/v1/bookings")
                        .with(clientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":77001,\"customerId\":11,\"quantity\":2}"))
                .andExpect(status().isCreated());

        // Role checks
        mockMvc.perform(get("/api/v1/admin/reports/events/{id}", eventId).with(clientJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/reports/summary").with(organizerJwt))
                .andExpect(status().isForbidden());

        // Organizer can read event report
        mockMvc.perform(get("/api/v1/admin/reports/events/{id}", eventId).with(organizerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(eventId))
                .andExpect(jsonPath("$.generatedAt").exists())
                .andExpect(jsonPath("$.capacity").value(10))
                .andExpect(jsonPath("$.heldSeats").value(5))
                .andExpect(jsonPath("$.remainingSeats").value(5))
                .andExpect(jsonPath("$.occupancyRatePercent").value(50.0))
                .andExpect(jsonPath("$.totalBookings").value(2))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.pendingBookings").value(1))
                .andExpect(jsonPath("$.confirmedSeats").value(3))
                .andExpect(jsonPath("$.confirmedRevenue").value(360.0));

        // Admin can read global summary
        mockMvc.perform(get("/api/v1/admin/reports/summary").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedAt").exists())
                .andExpect(jsonPath("$.confirmedBookings").isNumber())
                .andExpect(jsonPath("$.confirmedRevenue").isNumber());
    }
}
