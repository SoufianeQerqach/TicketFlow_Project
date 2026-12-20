package com.ticketflow.eventservice.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false"
})
@AutoConfigureMockMvc
class EventControllerTest {

    @Autowired
    MockMvc mockMvc;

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

    /** Creates a DRAFT event and returns its id, read from the Location header. */
    private String createEvent(String title, int capacity) throws Exception {
        String location = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, capacity)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    @Test
    void createReturns201WithAdminLocationAndDraftIsHiddenFromPublicEndpoint() throws Exception {
        String id = createEvent(uniqueTitle("concert"), 100);

        // FR-003 & §7.2: DRAFT must NEVER be exposed on the public GET /api/v1/events/{id}
        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isNotFound());

        // Admin endpoint can read the DRAFT
        mockMvc.perform(get("/api/v1/admin/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.capacity").value(100));

        // Once published, public GET /api/v1/events/{id} returns 200
        mockMvc.perform(post("/api/v1/events/{id}/publish", id))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void rejectsABlankTitleAndAZeroCapacity() throws Exception {
        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("", 0)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAStartDateInThePast() throws Exception {
        mockMvc.perform(post("/api/v1/events")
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

        String jazzLocation = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(jazzTitle, "Rabat", "JAZZ",
                                Instant.now().plus(15, ChronoUnit.DAYS), "220.00", 300)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        String jazzId = jazzLocation.substring(jazzLocation.lastIndexOf('/') + 1);
        mockMvc.perform(post("/api/v1/events/{id}/publish", jazzId)).andExpect(status().isOk());

        String sportLocation = mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(sportTitle, "Casablanca", "SPORT",
                                Instant.now().plus(20, ChronoUnit.DAYS), "80.00", 500)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        String sportId = sportLocation.substring(sportLocation.lastIndexOf('/') + 1);
        mockMvc.perform(post("/api/v1/events/{id}/publish", sportId)).andExpect(status().isOk());

        // Paginated response without drafts
        mockMvc.perform(get("/api/v1/events").param("page", "0").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.title=='" + jazzTitle + "')]").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.title=='" + draftTitle + "')]").isEmpty());

        // Combined filters (q + venue + category + minPrice/maxPrice)
        mockMvc.perform(get("/api/v1/events")
                        .param("q", "jazz")
                        .param("venue", "rabat")
                        .param("category", "jazz")
                        .param("minPrice", "200")
                        .param("maxPrice", "250"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value(jazzTitle));

        // Invalid pagination or price bounds -> 400 Bad Request
        mockMvc.perform(get("/api/v1/events").param("size", "100"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/events").param("minPrice", "300").param("maxPrice", "100"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publishThenCloseThenArchive() throws Exception {
        String id = createEvent(uniqueTitle("flow"), 100);

        mockMvc.perform(post("/api/v1/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(post("/api/v1/events/{id}/close", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(post("/api/v1/events/{id}/archive", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
    }

    @Test
    void invalidTransitionsReturn409() throws Exception {
        String id = createEvent(uniqueTitle("transition"), 100);

        // a DRAFT cannot be closed
        mockMvc.perform(post("/api/v1/events/{id}/close", id)).andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/events/{id}/publish", id)).andExpect(status().isOk());
        // already published
        mockMvc.perform(post("/api/v1/events/{id}/publish", id)).andExpect(status().isConflict());
        // published cannot be archived without closing first
        mockMvc.perform(post("/api/v1/events/{id}/archive", id)).andExpect(status().isConflict());
    }

    @Test
    void theCapacityOfAPublishedEventCanGrowButNotShrink() throws Exception {
        String title = uniqueTitle("capacity");
        String id = createEvent(title, 100);
        mockMvc.perform(post("/api/v1/events/{id}/publish", id)).andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, 50)))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/events/{id}", id)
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
