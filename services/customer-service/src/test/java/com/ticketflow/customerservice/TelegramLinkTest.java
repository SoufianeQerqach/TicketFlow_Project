package com.ticketflow.customerservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
class TelegramLinkTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void generateSingleUseCodeVerifyAndRevoke() throws Exception {
        var clientJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))
                .jwt(j -> j.subject("sub-tg-1"));
        var adminJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.subject("admin-tg"));

        // Initially unlinked
        mockMvc.perform(get("/api/v1/me/telegram").with(clientJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));

        // Authenticated customer generates short-lived single-use code
        String codeJson = mockMvc.perform(post("/api/v1/me/telegram/link-code").with(clientJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").isString())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(codeJson, "$.code");

        // Regular client cannot call verify endpoint directly
        mockMvc.perform(post("/api/v1/customers/telegram/verify")
                        .with(clientJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"telegramChatId\":\"123456\"}"))
                .andExpect(status().isForbidden());

        // Trusted bot/admin consumes code once
        mockMvc.perform(post("/api/v1/customers/telegram/verify")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"telegramChatId\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerSub").value("sub-tg-1"))
                .andExpect(jsonPath("$.telegramChatId").value("123456"))
                .andExpect(jsonPath("$.status").value("LINKED"));

        // Replaying the same single-use code fails with 409 Conflict
        mockMvc.perform(post("/api/v1/customers/telegram/verify")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"telegramChatId\":\"999999\"}"))
                .andExpect(status().isConflict());

        // Customer now sees linked status
        mockMvc.perform(get("/api/v1/me/telegram").with(clientJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true))
                .andExpect(jsonPath("$.telegramChatId").value("123456"));

        // Customer revokes link
        mockMvc.perform(delete("/api/v1/me/telegram").with(clientJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me/telegram").with(clientJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
    }
}
