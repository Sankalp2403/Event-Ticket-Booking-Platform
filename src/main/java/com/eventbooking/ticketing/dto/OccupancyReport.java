package com.eventbooking.ticketing.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Seat occupancy per show plus overall totals. occupancyPercent = booked / total seats. revenue = sum of booked seat prices. */
public record OccupancyReport(Totals totals, List<Row> shows) {

    public record Row(Long showId, String eventTitle, String venueName, String city, LocalDateTime startTime, String status,
                      long totalSeats, long booked, long held, long available, double occupancyPercent, BigDecimal revenue) { }

    public record Totals(int shows, long totalSeats, long booked, long held, long available,
                         double occupancyPercent, BigDecimal revenue) { }
}
