package com.eventbooking.ticketing.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RefundCalculatorTest {

    @Test
    void fullRefundWhenAtLeast24HoursAway() {
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(48))).isEqualTo(100);
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(24))).isEqualTo(100);   // boundary
    }

    @Test
    void halfRefundBetween2And24Hours() {
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(23).plusMinutes(59))).isEqualTo(50);
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(2))).isEqualTo(50);     // boundary
    }

    @Test
    void noRefundUnder2HoursOrAfterStart() {
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(1).plusMinutes(59))).isEqualTo(0);
        assertThat(RefundCalculator.refundPercent(Duration.ZERO)).isEqualTo(0);
        assertThat(RefundCalculator.refundPercent(Duration.ofHours(-3))).isEqualTo(0);
    }

    @Test
    void refundAmountIsRoundedToTwoDecimals() {
        assertThat(RefundCalculator.refundAmount(new BigDecimal("1000.00"), 50)).isEqualByComparingTo("500.00");
        assertThat(RefundCalculator.refundAmount(new BigDecimal("1000.00"), 100)).isEqualByComparingTo("1000.00");
        assertThat(RefundCalculator.refundAmount(new BigDecimal("333.33"), 50)).isEqualByComparingTo("166.67");
    }
}
