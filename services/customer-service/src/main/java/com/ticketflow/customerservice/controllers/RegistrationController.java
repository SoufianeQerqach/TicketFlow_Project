package com.ticketflow.customerservice.controllers;

import com.ticketflow.customerservice.dto.CustomerResponse;
import com.ticketflow.customerservice.dto.RegisterRequest;
import com.ticketflow.customerservice.service.KeycloakRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Registration", description = "Native TicketFlow client self-registration")
public class RegistrationController {

    private final KeycloakRegistrationService registrationService;

    public RegistrationController(KeycloakRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new CLIENT account in Keycloak and TicketFlow")
    public CustomerResponse register(@Valid @RequestBody RegisterRequest request) {
        return CustomerResponse.from(registrationService.registerClient(request));
    }
}
