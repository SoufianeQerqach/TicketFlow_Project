package com.ticketflow.paymentservice.entities;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketflow.paymentservice.exceptions.PaymentRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PaymentAttemptTest {

    private static PaymentAttempt attempt() {
        return new PaymentAttempt(1L, 42L, new BigDecimal("300.00"), "MAD", "SIMULATED", Instant.now());
    }

    @Test
    void transitionsReportWhetherTheStateReallyChanged() {
        PaymentAttempt p = attempt();

        assertThat(p.markSucceeded(Instant.now())).isTrue();
        assertThat(p.markSucceeded(Instant.now())).isFalse();
        assertThat(p.markRefunded(Instant.now())).isTrue();
        assertThat(p.markRefunded(Instant.now())).isFalse();
    }

    @Test
    void forbidsTransitionsIncompatibleWithTheState() {
        PaymentAttempt paid = attempt();
        paid.markSucceeded(Instant.now());
        assertThatThrownBy(() -> paid.markFailed("x", Instant.now())).isInstanceOf(PaymentRuleException.class);
        assertThatThrownBy(() -> paid.markCancelled("x", Instant.now())).isInstanceOf(PaymentRuleException.class);

        assertThatThrownBy(() -> attempt().markRefunded(Instant.now())).isInstanceOf(PaymentRuleException.class);
    }

    @Test
    void referenceIsUniqueAndOpaque() {
        assertThat(attempt().getExternalReference()).isNotEqualTo(attempt().getExternalReference());
    }
}
