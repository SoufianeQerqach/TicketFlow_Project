package com.ticketflow.paymentservice;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** §7.2: the simulation endpoint is forbidden outside demo environments. */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "ticketflow.scheduling.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "ticketflow.payment.simulation-enabled=false"})
@AutoConfigureMockMvc
class SimulationDisabledTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void simulateIsForbiddenWhenSimulationIsDisabled() throws Exception {
        mockMvc.perform(post("/api/v1/payments/{id}/simulate", 1)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenario\":\"SUCCESS\"}"))
                .andExpect(status().isForbidden());
    }
}
