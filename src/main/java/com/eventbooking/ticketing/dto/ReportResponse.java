package com.eventbooking.ticketing.dto;

import java.time.LocalDateTime;

public record ReportResponse(Long id, String targetType, Long targetId, String targetLabel, String reason, String details,
                             String status, String reporter, String adminNote, LocalDateTime createdAt) { }
