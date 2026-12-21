package com.ticketflow.bookingservice.entities;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketflow.bookingservice.exceptions.BookingRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class BookingTest {

    private static Booking booking(int quantity) {
        return new Booking(1L, "Jazz night", 42L, quantity, new BigDecimal("150.00"), Instant.now());
    }

    @Test
    void startsPendingWithHoldExpirationAndComputesTheTotal() {
        Booking b = booking(3);

        assertThat(b.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(b.getTotalPrice()).isEqualByComparingTo("450.00");
        assertThat(b.getExpiresAt()).isAfter(b.getCreatedAt());
    }

    @Test
    void confirmIsIdempotentAndClearsExpiration() {
        Booking b = booking(2);
        Instant now = b.getCreatedAt().plus(1, ChronoUnit.MINUTES);

        assertThat(b.confirm(now)).isTrue();
        assertThat(b.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(b.getConfirmedAt()).isEqualTo(now);
        assertThat(b.getExpiresAt()).isNull();

        // Second confirmation call is idempotent (returns false)
        assertThat(b.confirm(now.plusSeconds(5))).isFalse();
    }

    @Test
    void expiredBookingCannotBeConfirmedOrCancelled() {
        Booking b = booking(1);
        b.expire();

        assertThat(b.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThatThrownBy(() -> b.confirm(Instant.now())).isInstanceOf(BookingRuleException.class);
        assertThatThrownBy(b::cancel).isInstanceOf(BookingRuleException.class);
    }

    @Test
    void cancelledOnlyOnce() {
        Booking b = booking(1);
        b.cancel();

        assertThat(b.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThatThrownBy(b::cancel).isInstanceOf(BookingRuleException.class);
    }

    @Test
    void refusesAnEmptyBooking() {
        assertThatThrownBy(() -> booking(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyPendingAndConfirmedBookingsHoldSeats() {
        assertThat(BookingStatus.PENDING.holdsSeats()).isTrue();
        assertThat(BookingStatus.CONFIRMED.holdsSeats()).isTrue();
        assertThat(BookingStatus.CANCELLED.holdsSeats()).isFalse();
        assertThat(BookingStatus.EXPIRED.holdsSeats()).isFalse();
    }
}
