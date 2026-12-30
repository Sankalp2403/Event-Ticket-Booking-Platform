package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.enums.GroupStatus;
import com.eventbooking.ticketing.enums.VibeTag;

public record GroupResponse(
    Long id,
    Long showId,
    String title,
    String description,
    Integer maxMembers,
    Integer memberCount,
    VibeTag vibeTag,
    GroupStatus status
) {}
