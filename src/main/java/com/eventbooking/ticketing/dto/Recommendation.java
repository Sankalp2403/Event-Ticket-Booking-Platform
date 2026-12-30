package com.eventbooking.ticketing.dto;

import java.time.LocalDateTime;

/** kind is TICKETED or COMMUNITY. distanceKm is null when the caller sent no location. */
public record Recommendation(String kind, Long id, String title, String category, LocalDateTime startTime,
                             String venueName, Double distanceKm, String reason, double score) { }
