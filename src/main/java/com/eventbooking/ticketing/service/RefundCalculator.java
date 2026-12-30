package com.eventbooking.ticketing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/** Refund policy: 24 hours or more before the show = 100%, 2 hours or more = 50%, otherwise 0%. */
public final class RefundCalculator {

    private RefundCalculator() {}

    public static int refundPercent(Duration untilShow) {
        if (untilShow.compareTo(Duration.ofHours(24)) >= 0) return 100;
        if (untilShow.compareTo(Duration.ofHours(2)) >= 0) return 50;
        return 0;
    }

    public static BigDecimal refundAmount(BigDecimal total, int percent) {
        return total.multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
