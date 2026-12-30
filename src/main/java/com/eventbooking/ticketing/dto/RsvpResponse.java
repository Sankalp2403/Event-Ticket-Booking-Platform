package com.eventbooking.ticketing.dto;

public record RsvpResponse(Long eventId, String status, int rsvpCount, Integer maxCapacity) {}
