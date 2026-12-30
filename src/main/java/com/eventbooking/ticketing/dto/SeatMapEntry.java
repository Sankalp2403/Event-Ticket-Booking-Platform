package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.enums.SeatStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One seat on the public seat map. Deliberately exposes NO user data (heldBy stays private).
 * A HELD seat whose hold already ran out is shown as AVAILABLE, matching what the hold
 * algorithm will accept.
 */
public record SeatMapEntry(Long showSeatId, String row, Integer seatNo, String category,
                           BigDecimal price, String status) {
    public static SeatMapEntry of(ShowSeat ss, LocalDateTime now) {
        SeatStatus status = ss.getStatus();
        if (status == SeatStatus.HELD && ss.getHeldUntil() != null && ss.getHeldUntil().isBefore(now)) {
            status = SeatStatus.AVAILABLE;
        }
        return new SeatMapEntry(ss.getId(), ss.getSeat().getRowLabel(), ss.getSeat().getSeatNo(),
                ss.getSeat().getCategory(), ss.getPrice(), status.name());
    }
}
