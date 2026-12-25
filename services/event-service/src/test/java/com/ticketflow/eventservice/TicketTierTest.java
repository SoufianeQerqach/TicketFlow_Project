package com.ticketflow.eventservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
        "spring.cloud.config.enabled=false"
})
@AutoConfigureMockMvc
class TicketTierTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void tiersAreHiddenOnDraftAndExposedOnPublishedEvent() throws Exception {
        var organizerJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"))
                .jwt(j -> j.subject("org-tier"));
        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("client-tier"));

        String eventBody = """
                {"title":"Tiered Concert","summary":"Multi-tier","description":"VIP and Standard","category":"MUSIC","venue":"Casablanca","organizerName":"TicketFlow Live","startsAt":"%s","price":100.00,"capacity":200}
                """.formatted(Instant.now().plus(15, ChronoUnit.DAYS));

        String createdEvent = mockMvc.perform(post("/api/v1/events")
                        .with(organizerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number eventId = JsonPath.read(createdEvent, "$.id");

        // Client cannot add a tier
        mockMvc.perform(post("/api/v1/events/{id}/tiers", eventId)
                        .with(clientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"VIP\",\"price\":350.00,\"capacity\":40}"))
                .andExpect(status().isForbidden());

        // Organizer adds STANDARD and VIP tiers
        String vipJson = mockMvc.perform(post("/api/v1/events/{id}/tiers", eventId)
                        .with(organizerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"VIP\",\"price\":350.00,\"capacity\":40}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("VIP"))
                .andReturn().getResponse().getContentAsString();
        Number vipId = JsonPath.read(vipJson, "$.id");

        mockMvc.perform(post("/api/v1/events/{id}/tiers", eventId)
                        .with(organizerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"STANDARD\",\"price\":100.00,\"capacity\":160}"))
                .andExpect(status().isCreated());

        // Draft event tiers must NOT leak publicly (404)
        mockMvc.perform(get("/api/v1/events/{id}/tiers", eventId))
                .andExpect(status().isNotFound());

        // Publish event -> tiers are now publicly listed sorted by price asc
        mockMvc.perform(post("/api/v1/events/{id}/publish", eventId).with(organizerJwt))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/events/{id}/tiers", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("STANDARD"))
                .andExpect(jsonPath("$[1].name").value("VIP"));

        // Organizer deletes VIP tier
        mockMvc.perform(delete("/api/v1/events/{id}/tiers/{tierId}", eventId, vipId).with(organizerJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/events/{id}/tiers", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}
