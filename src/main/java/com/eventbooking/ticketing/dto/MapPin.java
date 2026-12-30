package com.eventbooking.ticketing.dto;

import java.time.LocalDateTime;

/**
 * One marker on the event map. kind is TICKETED (a show at a venue) or COMMUNITY. For community events the
 * coordinates are blurred to about 1 km (approximate = true); the exact spot is not published.
 */
public record MapPin(String kind, Long id, String title, String category, String venueName, String city,
                     double lat, double lng, double distanceKm, LocalDateTime startTime, boolean approximate) { }
