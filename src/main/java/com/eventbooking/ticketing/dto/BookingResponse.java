package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.Booking;
import com.eventbooking.ticketing.entity.ShowSeat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * What the API returns for a booking. Never return the Booking entity itself: it points to
 * User (with passwordHash) and to lazy proxies that cannot be serialized.
 */
public record BookingResponse(
        Long bookingId,
        Long showId,
        String status,
        BigDecimal totalAmount,
        LocalDateTime createdAt,
        List<Long> showSeatIds
) {
    public static BookingResponse of(Booking booking, List<ShowSeat> seats) {
        return new BookingResponse(
                booking.getId(),
                booking.getShow().getId(),
                booking.getStatus().name(),
                booking.getTotalAmount(),
                booking.getCreatedAt(),
                seats.stream().map(ShowSeat::getId).toList()
        );
    }
}
