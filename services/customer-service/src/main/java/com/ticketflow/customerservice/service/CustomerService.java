package com.ticketflow.customerservice.service;

import com.ticketflow.customerservice.dto.CustomerRequest;
import com.ticketflow.customerservice.dto.NotificationPreferencesRequest;
import com.ticketflow.customerservice.entities.Customer;
import com.ticketflow.customerservice.exceptions.CustomerNotFoundException;
import com.ticketflow.customerservice.exceptions.DuplicateEmailException;
import com.ticketflow.customerservice.repos.CustomerRepo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CustomerService {

    public static final int MAX_PAGE_SIZE = 50;

    private final CustomerRepo repo;

    public CustomerService(CustomerRepo repo) {
        this.repo = repo;
    }

    public Customer create(CustomerRequest request) {
        String email = normalize(request.email());
        if (repo.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }
        return repo.save(new Customer(
                request.firstName().trim(), request.lastName().trim(), email, request.phone()));
    }

    @Transactional(readOnly = true)
    public Customer get(Long id) {
        return repo.findById(id).orElseThrow(() -> new CustomerNotFoundException(id));
    }

    /** Loads or creates the business profile linked to an authenticated OIDC subject (FR-005). */
    public Customer getOrCreateByExternalId(String externalId, String firstName, String lastName, String email) {
        return repo.findByExternalId(externalId).orElseGet(() -> {
            String normalizedEmail = normalize(email != null ? email : externalId + "@ticketflow.local");
            if (repo.existsByEmail(normalizedEmail)) {
                throw new DuplicateEmailException(normalizedEmail);
            }
            return repo.save(new Customer(
                    externalId,
                    firstName != null && !firstName.isBlank() ? firstName.trim() : "User",
                    lastName != null && !lastName.isBlank() ? lastName.trim() : "TicketFlow",
                    normalizedEmail,
                    null));
        });
    }

    public Customer updateByExternalId(String externalId, CustomerRequest request) {
        Customer customer = repo.findByExternalId(externalId)
                .orElseThrow(() -> new CustomerNotFoundException(-1L));
        String email = normalize(request.email());
        if (!customer.getEmail().equals(email) && repo.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }
        customer.update(request.firstName().trim(), request.lastName().trim(), email, request.phone());
        return customer;
    }

    public Customer updatePreferencesByExternalId(String externalId, NotificationPreferencesRequest request) {
        Customer customer = repo.findByExternalId(externalId)
                .orElseThrow(() -> new CustomerNotFoundException(-1L));
        customer.updatePreferences(request.emailNotificationsEnabled(), request.telegramNotificationsEnabled());
        return customer;
    }

    public Customer closeByExternalId(String externalId) {
        Customer customer = repo.findByExternalId(externalId)
                .orElseThrow(() -> new CustomerNotFoundException(-1L));
        customer.closeAccount();
        return customer;
    }

    @Transactional(readOnly = true)
    public Page<Customer> list(String email, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (email == null || email.isBlank()) {
            return repo.findAll(pageable);
        }
        return repo.findByEmailIgnoreCase(normalize(email), pageable);
    }

    public Customer update(Long id, CustomerRequest request) {
        Customer customer = get(id);
        String email = normalize(request.email());
        if (!customer.getEmail().equals(email) && repo.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }
        customer.update(request.firstName().trim(), request.lastName().trim(), email, request.phone());
        return customer;
    }

    public Customer updatePreferences(Long id, NotificationPreferencesRequest request) {
        Customer customer = get(id);
        customer.updatePreferences(request.emailNotificationsEnabled(), request.telegramNotificationsEnabled());
        return customer;
    }

    public Customer closeAccount(Long id) {
        Customer customer = get(id);
        customer.closeAccount();
        return customer;
    }

    public void delete(Long id) {
        repo.delete(get(id));
    }

    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
