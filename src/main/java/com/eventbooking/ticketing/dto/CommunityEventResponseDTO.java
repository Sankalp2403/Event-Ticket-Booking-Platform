package com.eventbooking.ticketing.dto;

import java.time.LocalDateTime;
import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.enums.EventType;

public record CommunityEventResponseDTO(
        Long id,
        String title,
        String description,
        EventType eventType,
        LocalDateTime startTime,
        String locationName,
        Integer maxCapacity
) {
    public static CommunityEventResponse of(CommunityEvent e) {
        return new CommunityEventResponse(
                e.getId(),
                e.getTitle(),
                e.getDescription(),
                e.getEventType(),
                e.getStartTime(),
                e.getLocationName(),
                e.getMaxCapacity()
        );
    }
}