package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.enums.BookingStatus;
import com.eventbooking.ticketing.repository.BookingRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class HoldExpiryService {

    private final ShowSeatRepository showSeatRepository;
    private final BookingRepository bookingRepository;
    private final Clock clock;

    /** Frees seats whose hold ran out and marks unpaid bookings EXPIRED. One transaction. */
    @Transactional
    public void releaseExpired() {
        LocalDateTime now = LocalDateTime.now(clock);
        int seats = showSeatRepository.releaseExpiredHolds(now);
        int bookings = bookingRepository.expirePending(BookingStatus.PENDING, BookingStatus.EXPIRED,
                now.minusMinutes(HoldService.HOLD_MINUTES));
        if (seats > 0 || bookings > 0) {
            log.info("Hold expiry: released {} seat(s), expired {} booking(s)", seats, bookings);
        }
    }
}
