package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.enums.TimeSlot;

import java.time.LocalDateTime;

public record ShowResponse(Long id, Long eventId, Long venueId, String venueName, String city,
                           LocalDateTime startTime, String status, String slot) {
    public static ShowResponse of(Show s) {
        return new ShowResponse(s.getId(), s.getEvent().getId(), s.getVenue().getId(),
                s.getVenue().getName(), s.getVenue().getCity(), s.getStartTime(), s.getStatus().name(),
                TimeSlot.of(s.getStartTime().toLocalTime()).name());
    }
}
