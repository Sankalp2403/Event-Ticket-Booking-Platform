package com.eventbooking.ticketing.dto;

import java.math.BigDecimal;

public record CancelResponse(Long bookingId, String status, int refundPercent, BigDecimal refundAmount) {}
