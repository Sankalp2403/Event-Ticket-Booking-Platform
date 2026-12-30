package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.Booking;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One row of "My bookings". Needs show and event to be fetched (see BookingRepository.findMyBookings). */
public record BookingSummary(Long bookingId, Long showId, String eventTitle, LocalDateTime showStartTime,
                             String status, BigDecimal totalAmount, LocalDateTime createdAt) {
    public static BookingSummary of(Booking b) {
        return new BookingSummary(b.getId(), b.getShow().getId(), b.getShow().getEvent().getTitle(),
                b.getShow().getStartTime(), b.getStatus().name(), b.getTotalAmount(), b.getCreatedAt());
    }
}
