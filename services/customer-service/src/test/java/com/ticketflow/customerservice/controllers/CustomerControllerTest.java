package com.ticketflow.customerservice.controllers;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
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

@SpringBootTest
@AutoConfigureMockMvc
class CustomerControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private static String body(String email) {
        return """
                {"firstName":"John","lastName":"Doe","email":"%s","phone":"+212600000000"}
                """.formatted(email);
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    @Test
    void createThenGetThenListPaginatedThenDelete() throws Exception {
        String email = uniqueEmail();
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        String location = mockMvc.perform(post("/api/v1/customers").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(email)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.emailNotificationsEnabled").value(true))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(URI.create(location)).with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("John"));

        mockMvc.perform(get("/api/v1/customers").with(adminJwt).param("email", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value(email.toLowerCase()));

        mockMvc.perform(delete(URI.create(location)).with(adminJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(URI.create(location)).with(adminJwt))
                .andExpect(status().isNotFound());
    }

    @Test
    void enforcesAuthenticationAndAdminOnlyOnListAndDelete() throws Exception {
        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"));

        mockMvc.perform(get("/api/v1/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customers").with(clientJwt)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/customers/1").with(clientJwt)).andExpect(status().isForbidden());
    }

    @Test
    void authenticatedUserManagesOwnProfileViaJwtSubject() throws Exception {
        String sub = "kc-" + UUID.randomUUID();
        String email = uniqueEmail();
        var userJwt = jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject(sub).claim("given_name", "Sara").claim("family_name", "Ali").claim("email", email));

        mockMvc.perform(get("/api/v1/me/profile").with(userJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Sara"))
                .andExpect(jsonPath("$.email").value(email.toLowerCase()));

        mockMvc.perform(put("/api/v1/me/preferences").with(userJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailNotificationsEnabled\":false,\"telegramNotificationsEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotificationsEnabled").value(false))
                .andExpect(jsonPath("$.telegramNotificationsEnabled").value(true));
    }

    @Test
    void updatesPreferencesAndClosesAccount() throws Exception {
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        String location = mockMvc.perform(post("/api/v1/customers").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueEmail())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        URI uri = URI.create(location);

        mockMvc.perform(put(uri + "/preferences").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailNotificationsEnabled\":false,\"telegramNotificationsEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotificationsEnabled").value(false))
                .andExpect(jsonPath("$.telegramNotificationsEnabled").value(true));

        mockMvc.perform(post(uri + "/close").with(adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.emailNotificationsEnabled").value(false))
                .andExpect(jsonPath("$.telegramNotificationsEnabled").value(false));

        mockMvc.perform(put(uri).with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(uniqueEmail())))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidEmailAndOutOfBoundsPageSize() throws Exception {
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mockMvc.perform(post("/api/v1/customers").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("not-an-email")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/customers").with(adminJwt).param("size", "500"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsDuplicateEmail() throws Exception {
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        String email = uniqueEmail();
        mockMvc.perform(post("/api/v1/customers").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(email)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/customers").with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(email)))
                .andExpect(status().isConflict());
    }
}
