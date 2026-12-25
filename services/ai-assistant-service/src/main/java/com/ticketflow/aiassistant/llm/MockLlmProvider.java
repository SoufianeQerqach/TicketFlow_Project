package com.ticketflow.aiassistant.llm;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Deterministic local LLM adapter for zero-secret development, CI and reproducible demos (§1, §8.1).
 */
@Component
public class MockLlmProvider implements LlmProvider {

    @Override
    public String providerName() {
        return "mock";
    }

    @Override
    @SuppressWarnings("unchecked")
    public String synthesize(String userMessage, String toolName, Object toolData, List<String> recentHistory) {
        if (toolName == null) {
            return "Bonjour ! Je suis l'assistant TicketFlow. Vous pouvez me demander la liste des événements publics, "
                    + "les détails d'un événement, ou le statut de vos réservations (après liaison de votre compte).";
        }
        if ("search_public_events".equals(toolName) && toolData instanceof Map<?, ?> map) {
            Object content = map.get("content");
            if (content instanceof List<?> items && !items.isEmpty()) {
                StringBuilder sb = new StringBuilder("Voici les événements publics trouvés :\n");
                for (Object item : items) {
                    if (item instanceof Map<?, ?> ev) {
                        sb.append("- #").append(ev.get("id"))
                                .append(" ").append(ev.get("title"))
                                .append(" (").append(ev.get("venue")).append(", ")
                                .append(ev.get("price")).append(" MAD)\n");
                    }
                }
                return sb.toString().trim();
            }
            return "Aucun événement public ne correspond à votre recherche pour le moment.";
        }
        if ("get_public_event".equals(toolName) && toolData instanceof Map<?, ?> ev) {
            return "Événement #" + ev.get("id") + " : " + ev.get("title")
                    + " — Lieu : " + ev.get("venue")
                    + ", Prix : " + ev.get("price") + " MAD, Statut : " + ev.get("status") + ".";
        }
        if ("get_my_bookings".equals(toolName) && toolData instanceof Map<?, ?> map) {
            Object content = map.get("content");
            if (content instanceof List<?> items && !items.isEmpty()) {
                StringBuilder sb = new StringBuilder("Vos réservations :\n");
                for (Object item : items) {
                    if (item instanceof Map<?, ?> b) {
                        sb.append("- Réservation #").append(b.get("id"))
                                .append(" : ").append(b.get("eventTitle"))
                                .append(" (").append(b.get("status")).append(")\n");
                    }
                }
                return sb.toString().trim();
            }
            return "Vous n'avez aucune réservation enregistrée.";
        }
        return "Données récupérées via " + toolName + " : " + toolData;
    }
}
