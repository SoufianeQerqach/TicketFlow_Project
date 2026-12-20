package com.ticketflow.ticketservice.entities;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketflow.ticketservice.exceptions.TicketRuleException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TicketTest {

    private static Ticket ticket() {
        return new Ticket(1L, 1, 42L, 9L, "Jazz night", "STANDARD", Instant.now());
    }

    @Test
    void codesAreUnpredictableAndUnique() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            codes.add(Ticket.generateCode());
        }
        assertThat(codes).hasSize(1000);
    }

    @Test
    void usedOnceAndVoidOnlyWhenUnused() {
        Ticket used = ticket();
        used.use(Instant.now());
        assertThat(used.getStatus()).isEqualTo(TicketStatus.USED);
        assertThatThrownBy(() -> used.use(Instant.now())).isInstanceOf(TicketRuleException.class);
        assertThat(used.voidTicket()).isFalse();
        assertThat(used.getStatus()).isEqualTo(TicketStatus.USED);

        Ticket fresh = ticket();
        assertThat(fresh.voidTicket()).isTrue();
        assertThatThrownBy(() -> fresh.use(Instant.now())).isInstanceOf(TicketRuleException.class);
    }
}
