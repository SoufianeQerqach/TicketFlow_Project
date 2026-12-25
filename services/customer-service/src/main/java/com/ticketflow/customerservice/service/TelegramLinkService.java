package com.ticketflow.customerservice.service;

import com.ticketflow.customerservice.entities.TelegramLink;
import com.ticketflow.customerservice.repos.TelegramLinkRepo;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages short-lived, single-use, revocable Telegram account links (FR-017).
 */
@Service
@Transactional
public class TelegramLinkService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TelegramLinkRepo repo;
    private final Duration codeTtl;

    public TelegramLinkService(
            TelegramLinkRepo repo,
            @Value("${ticketflow.telegram.link-code-ttl:10m}") Duration codeTtl) {
        this.repo = repo;
        this.codeTtl = codeTtl;
    }

    /** Generates a new short-lived, single-use code for the authenticated customer, revoking prior pending codes. */
    public TelegramLink generateCode(String customerSub) {
        List<TelegramLink> priorPending = repo.findByCustomerSubAndStatusIn(
                customerSub, List.of(TelegramLink.Status.PENDING));
        priorPending.forEach(TelegramLink::revoke);

        Instant now = Instant.now();
        String code = generateOpaqueCode();
        return repo.save(new TelegramLink(customerSub, code, now.plus(codeTtl), now));
    }

    @Transactional(readOnly = true)
    public Optional<TelegramLink> getActiveLink(String customerSub) {
        return repo.findFirstByCustomerSubAndStatusOrderByCreatedAtDesc(
                customerSub, TelegramLink.Status.LINKED);
    }

    /** Consumes a single-use code and binds the Telegram chat ID to the authenticated customer. */
    public TelegramLink verifyAndBind(String code, String telegramChatId) {
        TelegramLink link = repo.findByLinkCode(code == null ? "" : code.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Invalid Telegram link code"));
        link.confirm(telegramChatId, Instant.now());

        // Revoke any previous linked session for the same customer so only the latest link stays active
        List<TelegramLink> activeLinks = repo.findByCustomerSubAndStatusIn(
                link.getCustomerSub(), List.of(TelegramLink.Status.LINKED));
        for (TelegramLink other : activeLinks) {
            if (!other.getId().equals(link.getId())) {
                other.revoke();
            }
        }
        return repo.save(link);
    }

    /** Revokes all active and pending Telegram links for the authenticated customer. */
    public int revokeAll(String customerSub) {
        List<TelegramLink> links = repo.findByCustomerSubAndStatusIn(
                customerSub, List.of(TelegramLink.Status.PENDING, TelegramLink.Status.LINKED));
        links.forEach(TelegramLink::revoke);
        return links.size();
    }

    private static String generateOpaqueCode() {
        StringBuilder sb = new StringBuilder("TF-");
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
