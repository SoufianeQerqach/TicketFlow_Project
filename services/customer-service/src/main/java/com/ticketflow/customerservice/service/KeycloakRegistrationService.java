package com.ticketflow.customerservice.service;

import com.ticketflow.customerservice.dto.RegisterRequest;
import com.ticketflow.customerservice.entities.Customer;
import com.ticketflow.customerservice.exceptions.CustomerStateException;
import com.ticketflow.customerservice.exceptions.DuplicateEmailException;
import com.ticketflow.customerservice.repos.CustomerRepo;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Registers a new TicketFlow client through the native UI by creating the identity
 * in Keycloak (with the CLIENT role) and persisting the matching business profile.
 */
@Service
public class KeycloakRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(KeycloakRegistrationService.class);

    private final CustomerRepo customerRepo;
    private final RestClient restClient;
    private final String serverUrl;
    private final String realm;
    private final String adminUsername;
    private final String adminPassword;

    public KeycloakRegistrationService(
            CustomerRepo customerRepo,
            @Value("${keycloak.admin.server-url:http://localhost:8180}") String serverUrl,
            @Value("${keycloak.admin.realm:ticketflow}") String realm,
            @Value("${keycloak.admin.username:admin}") String adminUsername,
            @Value("${keycloak.admin.password:admin}") String adminPassword) {
        this.customerRepo = customerRepo;
        this.restClient = RestClient.builder().build();
        this.serverUrl = serverUrl.replaceAll("/+$", "");
        this.realm = realm;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Transactional
    public Customer registerClient(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String username = request.username().trim();

        if (customerRepo.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException(normalizedEmail);
        }

        String adminToken = fetchAdminToken();
        String keycloakUserId = createKeycloakUser(adminToken, username, normalizedEmail, request);
        assignClientRole(adminToken, keycloakUserId);

        String phone = request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null;
        Customer customer = new Customer(
                keycloakUserId,
                request.firstName().trim(),
                request.lastName().trim(),
                normalizedEmail,
                phone);
        return customerRepo.save(customer);
    }

    private String fetchAdminToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", adminUsername);
        form.add("password", adminPassword);

        try {
            Map<String, Object> tokenResponse = restClient.post()
                    .uri(serverUrl + "/realms/master/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (tokenResponse == null || tokenResponse.get("access_token") == null) {
                throw new IllegalStateException("Service d'authentification indisponible.");
            }
            return tokenResponse.get("access_token").toString();
        } catch (Exception ex) {
            log.error("Failed to obtain Keycloak admin token from {}: {}", serverUrl, ex.getMessage());
            throw new IllegalStateException("Impossible de contacter le service d'authentification Keycloak.");
        }
    }

    private String createKeycloakUser(String adminToken, String username, String email, RegisterRequest request) {
        Map<String, Object> payload = Map.of(
                "username", username,
                "email", email,
                "firstName", request.firstName().trim(),
                "lastName", request.lastName().trim(),
                "enabled", true,
                "emailVerified", true,
                "credentials", List.of(Map.of(
                        "type", "password",
                        "value", request.password(),
                        "temporary", false))
        );

        try {
            ResponseEntity<Void> response = restClient.post()
                    .uri(serverUrl + "/admin/realms/" + realm + "/users")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            URI location = response.getHeaders().getLocation();
            if (location == null || location.getPath() == null) {
                throw new IllegalStateException("Création du compte Keycloak incomplète.");
            }
            String path = location.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        } catch (HttpClientErrorException.Conflict ex) {
            throw new CustomerStateException("Ce nom d'utilisateur ou cette adresse email est déjà utilisé(e).");
        } catch (HttpClientErrorException ex) {
            log.warn("Keycloak rejected user registration for {}: status={}", username, ex.getStatusCode());
            throw new IllegalArgumentException("Données d'inscription refusées par le service d'authentification.");
        }
    }

    private void assignClientRole(String adminToken, String userId) {
        try {
            Map<String, Object> clientRole = restClient.get()
                    .uri(serverUrl + "/admin/realms/" + realm + "/roles/CLIENT")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (clientRole == null) {
                return;
            }
            restClient.post()
                    .uri(serverUrl + "/admin/realms/" + realm + "/users/" + userId + "/role-mappings/realm")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(clientRole))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Could not explicitly assign CLIENT role to user {}: {}", userId, ex.getMessage());
        }
    }
}
