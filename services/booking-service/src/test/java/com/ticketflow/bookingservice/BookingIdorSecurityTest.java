package com.ticketflow.bookingservice;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class BookingIdorSecurityTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EventClient eventClient;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void clientCannotReadOrCancelAnotherClientsBooking() throws Exception {
        long eventId = 66001L;
        when(eventClient.get(eventId)).thenReturn(new EventView(
                eventId, "IDOR Concert", Instant.now().plus(5, ChronoUnit.DAYS),
                new BigDecimal("100.00"), 50, "PUBLISHED"));

        var alice = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")).jwt(j -> j.subject("sub-alice"));
        var bob = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")).jwt(j -> j.subject("sub-bob"));
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.subject("sub-admin"));

        String created = mockMvc.perform(post("/api/v1/bookings")
                        .with(alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":66001,\"customerId\":1,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number bookingId = JsonPath.read(created, "$.id");

        // Owner and Admin can read
        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).with(alice)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).with(admin)).andExpect(status().isOk());

        // Another client (Bob) gets 403 Forbidden on read and cancel
        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).with(bob)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", bookingId).with(bob)).andExpect(status().isForbidden());
    }
}
