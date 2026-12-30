package com.eventbooking.ticketing.dto;

import java.math.BigDecimal;
import java.util.List;

/** Seats suggested for a squad. together = false means no row had room for everyone side by side. */
public record SeatSuggestion(Long squadId, Long showId, int groupSize, boolean together, String message, List<Seat> seats) {
    public record Seat(Long showSeatId, String row, int seatNo, BigDecimal price) { }
}
