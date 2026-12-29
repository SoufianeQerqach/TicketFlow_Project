package com.ticketflow.customerservice.controllers;

import com.ticketflow.customerservice.dto.CustomerRequest;
import com.ticketflow.customerservice.dto.CustomerResponse;
import com.ticketflow.customerservice.dto.NotificationPreferencesRequest;
import com.ticketflow.customerservice.dto.PageResponse;
import com.ticketflow.customerservice.entities.Customer;
import com.ticketflow.customerservice.service.CustomerService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse created = CustomerResponse.from(service.create(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    public CustomerResponse get(@PathVariable Long id, Authentication auth) {
        Customer customer = service.get(id);
        assertOwnerOrAdmin(customer, auth);
        return CustomerResponse.from(customer);
    }

    @GetMapping
    public PageResponse<CustomerResponse> list(
            @RequestParam(required = false) String email,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(email, page, size).map(CustomerResponse::from));
    }

    @PutMapping("/{id}")
    public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request, Authentication auth) {
        assertOwnerOrAdmin(service.get(id), auth);
        return CustomerResponse.from(service.update(id, request));
    }

    @PutMapping("/{id}/preferences")
    public CustomerResponse updatePreferences(
            @PathVariable Long id,
            @Valid @RequestBody NotificationPreferencesRequest request,
            Authentication auth) {
        assertOwnerOrAdmin(service.get(id), auth);
        return CustomerResponse.from(service.updatePreferences(id, request));
    }

    @PostMapping("/{id}/close")
    public CustomerResponse closeAccount(@PathVariable Long id, Authentication auth) {
        assertOwnerOrAdmin(service.get(id), auth);
        return CustomerResponse.from(service.closeAccount(id));
    }

    private static void assertOwnerOrAdmin(Customer customer, Authentication auth) {
        if (auth == null) return;
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!isAdmin && customer.getExternalId() != null && !customer.getExternalId().equals(auth.getName())) {
            throw new AccessDeniedException("Cannot access or modify another customer's account");
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
