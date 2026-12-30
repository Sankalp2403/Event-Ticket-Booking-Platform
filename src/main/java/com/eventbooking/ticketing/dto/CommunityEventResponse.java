package com.eventbooking.ticketing.dto;

import java.time.LocalDateTime;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.enums.EventType;

/**
 * CommunityEventResponse
 */
public class CommunityEventResponse {

    public CommunityEventResponse(Long id, String title, String description, EventType eventType,
            LocalDateTime startTime, String locationName, Integer maxCapacity) {
        //TODO Auto-generated constructor stub
    }

    public static LocalDateTime of(CommunityEvent event) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'of'");
    }

}
