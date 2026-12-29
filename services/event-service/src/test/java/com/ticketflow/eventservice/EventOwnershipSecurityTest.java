package com.ticketflow.eventservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class EventOwnershipSecurityTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void organizerCannotPublishAnotherOrganizersEventWhileAdminCan() throws Exception {
        var orgA = jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER")).jwt(j -> j.subject("org-A"));
        var orgB = jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER")).jwt(j -> j.subject("org-B"));
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.subject("admin-1"));

        String body = """
                {"title":"OrgA Show","summary":"Owned by A","description":"Show","category":"MUSIC","venue":"Rabat","organizerName":"Org A","startsAt":"%s","price":100.00,"capacity":100}
                """.formatted(Instant.now().plus(20, ChronoUnit.DAYS));

        String created = mockMvc.perform(post("/api/v1/events")
                        .with(orgA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number eventId = JsonPath.read(created, "$.id");

        // Org B cannot publish Org A's event
        mockMvc.perform(post("/api/v1/events/{id}/publish", eventId).with(orgB))
                .andExpect(status().isForbidden());

        // Admin CAN publish it
        mockMvc.perform(post("/api/v1/events/{id}/publish", eventId).with(admin))
                .andExpect(status().isOk());
    }
}
