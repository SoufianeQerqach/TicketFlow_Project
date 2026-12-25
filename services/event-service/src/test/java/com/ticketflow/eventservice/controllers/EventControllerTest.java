package com.ticketflow.eventservice.controllers;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false"
})
@AutoConfigureMockMvc
class EventControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static RequestPostProcessor organizer() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"))
                .jwt(j -> j.subject("org-1"));
    }

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-1"));
    }

    private static RequestPostProcessor client() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("client-1"));
    }

    private static String body(String title, String venue, String category,
                               Instant startsAt, String price, int capacity) {
        return """
                {"title":"%s","summary":"Short summary","description":"Live concert","category":"%s","venue":"%s","organizerName":"TicketFlow Live","startsAt":"%s","price":%s,"capacity":%d}
                """.formatted(title, category, venue, startsAt, price, capacity);
    }

    private static String body(String title, Instant startsAt, int capacity) {
        return body(title, "Casablanca", "MUSIC", startsAt, "150.00", capacity);
    }

    private static String body(String title, int capacity) {
        return body(title, Instant.now().plus(30, ChronoUnit.DAYS), capacity);
    }

    private static String uniqueTitle(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private String createEvent(String title, int capacity) throws Exception {
        String location = mockMvc.perform(post("/api/v1/events").with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, capacity)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    @Test
    void enforcesRoleMatrixAndRecordsPrivilegedAuditLogs() throws Exception {
        // Anonymous and CLIENT cannot create events or read admin endpoints
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueTitle("anon"), 10)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/events").with(client())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueTitle("client"), 10)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/events").with(client()))
                .andExpect(status().isForbidden());

        // ORGANIZER can create/publish, but cannot read ADMIN-only audit logs
        String id = createEvent(uniqueTitle("audited"), 50);
        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer())
                        .header("X-Correlation-Id", "corr-audit-1"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/audit").with(organizer()))
                .andExpect(status().isForbidden());

        // ADMIN can read the audit trail (FR-020)
        mockMvc.perform(get("/api/v1/admin/audit").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.action=='PUBLISH_EVENT' && @.actorSub=='org-1' && @.correlationId=='corr-audit-1')]").isNotEmpty());
    }

    @Test
    void createReturns201WithAdminLocationAndDraftIsHiddenFromPublicEndpoint() throws Exception {
        String id = createEvent(uniqueTitle("concert"), 100);

        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/admin/events/{id}", id).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.capacity").value(100));

        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void rejectsABlankTitleAndAZeroCapacity() throws Exception {
        mockMvc.perform(post("/api/v1/events").with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("", 0)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAStartDateInThePast() throws Exception {
        mockMvc.perform(post("/api/v1/events").with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueTitle("old"), Instant.now().minus(1, ChronoUnit.DAYS), 100)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void thePaginatedCatalogListsOnlyPublishedEventsAndSupportsCombinedFilters() throws Exception {
        String draftTitle = uniqueTitle("draft");
        String jazzTitle = uniqueTitle("jazz-rabat");
        String sportTitle = uniqueTitle("football-casa");

        createEvent(draftTitle, 100);

        String jazzLocation = mockMvc.perform(post("/api/v1/events").with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(jazzTitle, "Rabat", "JAZZ",
                                Instant.now().plus(15, ChronoUnit.DAYS), "220.00", 300)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        String jazzId = jazzLocation.substring(jazzLocation.lastIndexOf('/') + 1);
        mockMvc.perform(post("/api/v1/events/{id}/publish", jazzId).with(organizer())).andExpect(status().isOk());

        String sportLocation = mockMvc.perform(post("/api/v1/events").with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(sportTitle, "Casablanca", "SPORT",
                                Instant.now().plus(20, ChronoUnit.DAYS), "80.00", 500)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        String sportId = sportLocation.substring(sportLocation.lastIndexOf('/') + 1);
        mockMvc.perform(post("/api/v1/events/{id}/publish", sportId).with(organizer())).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/events").param("page", "0").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.title=='" + jazzTitle + "')]").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.title=='" + draftTitle + "')]").isEmpty());

        mockMvc.perform(get("/api/v1/events")
                        .param("q", "jazz")
                        .param("venue", "rabat")
                        .param("category", "jazz")
                        .param("minPrice", "200")
                        .param("maxPrice", "250"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value(jazzTitle));

        mockMvc.perform(get("/api/v1/events").param("size", "100"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/events").param("minPrice", "300").param("maxPrice", "100"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publishThenCloseThenArchive() throws Exception {
        String id = createEvent(uniqueTitle("flow"), 100);

        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(post("/api/v1/events/{id}/close", id).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(post("/api/v1/events/{id}/archive", id).with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    @Test
    void invalidTransitionsReturn409() throws Exception {
        String id = createEvent(uniqueTitle("transition"), 100);

        mockMvc.perform(post("/api/v1/events/{id}/close", id).with(organizer())).andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer())).andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/events/{id}/archive", id).with(organizer())).andExpect(status().isConflict());
    }

    @Test
    void theCapacityOfAPublishedEventCanGrowButNotShrink() throws Exception {
        String title = uniqueTitle("capacity");
        String id = createEvent(title, 100);
        mockMvc.perform(post("/api/v1/events/{id}/publish", id).with(organizer())).andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/events/{id}", id).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, 50)))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/events/{id}", id).with(organizer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, 150)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(150));
    }

    @Test
    void unknownEventReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/events/{id}", 999999)).andExpect(status().isNotFound());
    }
}
