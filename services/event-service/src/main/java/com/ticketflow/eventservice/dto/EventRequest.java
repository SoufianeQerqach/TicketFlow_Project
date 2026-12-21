package com.ticketflow.eventservice.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record EventRequest(
        @NotBlank @Size(max = 150) String title,
        @Size(max = 300) String summary,
        @Size(max = 2000) String description,
        @Size(max = 80) String category,
        @NotBlank @Size(max = 255) String venue,
        @Size(max = 150) String organizerName,
        @NotNull @Future Instant startsAt,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        @Positive int capacity) {

    public EventRequest(String title, String description, String venue,
                        Instant startsAt, BigDecimal price, int capacity) {
        this(title, null, description, null, venue, null, startsAt, price, capacity);
    }
}
