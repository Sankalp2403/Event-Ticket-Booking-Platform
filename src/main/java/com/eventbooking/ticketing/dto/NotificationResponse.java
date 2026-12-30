package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.enums.NotificationType;
import java.time.LocalDateTime;

public record NotificationResponse(
    Long id,
    NotificationType type,
    String message,
    String link,
    boolean isRead,
    LocalDateTime createdAt
) {}
