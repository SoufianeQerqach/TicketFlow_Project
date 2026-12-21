package com.ticketflow.paymentservice.dto;

import com.ticketflow.paymentservice.gateway.SimulationScenario;
import jakarta.validation.constraints.NotNull;

public record SimulateRequest(@NotNull SimulationScenario scenario) {
}
