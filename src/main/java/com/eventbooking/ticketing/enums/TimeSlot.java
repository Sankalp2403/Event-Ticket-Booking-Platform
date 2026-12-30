package com.eventbooking.ticketing.enums;

import java.time.LocalTime;

/** Part of the day a show starts in. Used for the time-slot filter and the labels on show times. */
public enum TimeSlot {
    MORNING,    // 05:00 - 11:59
    AFTERNOON,  // 12:00 - 16:59
    EVENING,    // 17:00 - 20:59
    NIGHT;      // 21:00 - 04:59

    public static TimeSlot of(LocalTime t) {
        int h = t.getHour();
        if (h >= 5 && h < 12) return MORNING;
        if (h >= 12 && h < 17) return AFTERNOON;
        if (h >= 17 && h < 21) return EVENING;
        return NIGHT;
    }
}
