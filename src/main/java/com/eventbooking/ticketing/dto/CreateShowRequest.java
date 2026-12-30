package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One price for every seat of the show (per-category pricing can come later). */
public record CreateShowRequest(
        @NotNull Long eventId,
        @NotNull Long venueId,
        @NotNull LocalDateTime startTime,
        @NotNull @DecimalMin("0.00") BigDecimal price
) {}
