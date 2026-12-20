package com.ticketflow.notificationservice.service;

import com.ticketflow.notificationservice.events.SourceEnvelope;
import java.util.Optional;

/** Customer-facing texts (French) for each business event that triggers a notification. */
public final class MessageTemplates {

    public record Message(String subject, String body) {
    }

    private MessageTemplates() {
    }

    /** Empty for event types that do not produce a notification. */
    public static Optional<Message> render(String eventType, SourceEnvelope.Payload p) {
        if (eventType == null) {
            return Optional.empty();
        }
        String title = p.eventTitle() == null || p.eventTitle().isBlank() ? "votre événement" : p.eventTitle();
        String ref = "#" + p.bookingId();
        return switch (eventType) {
            case "BookingCreated" -> Optional.of(new Message(
                    "Réservation " + ref + " en attente de paiement",
                    "Votre réservation pour " + title + " (" + p.quantity() + " place(s), total "
                            + p.totalPrice() + ") est en attente de paiement. Elle sera annulée "
                            + "automatiquement si le paiement n'est pas effectué à temps."));
            case "BookingConfirmed" -> Optional.of(new Message(
                    "Réservation " + ref + " confirmée",
                    "Votre réservation pour " + title + " est confirmée. Vos billets arrivent dans un instant."));
            case "BookingExpired" -> Optional.of(new Message(
                    "Réservation " + ref + " expirée",
                    "Le délai de paiement de votre réservation pour " + title
                            + " est dépassé : les places ont été libérées."));
            case "PaymentFailed" -> Optional.of(new Message(
                    "Paiement non abouti pour la réservation " + ref,
                    "Votre paiement n'a pas abouti (" + (p.reason() == null ? "raison inconnue" : p.reason())
                            + "). Vous pouvez réessayer tant que la réservation n'a pas expiré."));
            case "TicketIssued" -> Optional.of(new Message(
                    "Vos billets sont disponibles",
                    "Vos " + p.ticketCount() + " billet(s) pour " + title
                            + " sont disponibles dans votre espace client."));
            default -> Optional.empty();
        };
    }
}
