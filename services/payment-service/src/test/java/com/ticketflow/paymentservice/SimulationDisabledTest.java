package com.ticketflow.paymentservice;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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

    @Test
    void simulateIsForbiddenWhenSimulationIsDisabled() throws Exception {
        mockMvc.perform(post("/api/v1/payments/{id}/simulate", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenario\":\"SUCCESS\"}"))
                .andExpect(status().isForbidden());
    }
}
