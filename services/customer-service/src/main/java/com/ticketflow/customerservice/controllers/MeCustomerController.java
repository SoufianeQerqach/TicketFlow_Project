package com.ticketflow.customerservice.controllers;

import com.ticketflow.customerservice.dto.CustomerRequest;
import com.ticketflow.customerservice.dto.CustomerResponse;
import com.ticketflow.customerservice.dto.NotificationPreferencesRequest;
import com.ticketflow.customerservice.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated user profile strictly derived from the JWT subject (FR-005, FR-013). */
@RestController
@RequestMapping("/api/v1/me")
public class MeCustomerController {

    private final CustomerService service;

    public MeCustomerController(CustomerService service) {
        this.service = service;
    }

    @GetMapping("/profile")
    public CustomerResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return CustomerResponse.from(service.getOrCreateByExternalId(
                jwt.getSubject(),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("email")));
    }

    @PutMapping("/profile")
    public CustomerResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
                                          @Valid @RequestBody CustomerRequest request) {
        return CustomerResponse.from(service.updateByExternalId(jwt.getSubject(), request));
    }

    @PutMapping("/preferences")
    public CustomerResponse updatePreferences(@AuthenticationPrincipal Jwt jwt,
                                              @Valid @RequestBody NotificationPreferencesRequest request) {
        return CustomerResponse.from(service.updatePreferencesByExternalId(jwt.getSubject(), request));
    }

    @PostMapping("/close")
    public CustomerResponse closeAccount(@AuthenticationPrincipal Jwt jwt) {
        return CustomerResponse.from(service.closeByExternalId(jwt.getSubject()));
    }
}
