package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.HoldRequest;
import com.eventbooking.ticketing.dto.HoldResponse;
import com.eventbooking.ticketing.entity.Booking;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.BookingStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.BookingRepository;
import com.eventbooking.ticketing.repository.ShowRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HoldService {

    public static final int HOLD_MINUTES = 10;

    private final ShowSeatRepository showSeatRepository;
    private final ShowRepository showRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Transactional
    public HoldResponse holdSeats(String email, HoldRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Long showId = request.getShowId();
        List<Long> seatIds = request.getSeatIds();

        if (new HashSet<>(seatIds).size() != seatIds.size()) {
            throw new BadRequestException("Duplicate seat IDs are not allowed.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new ResourceNotFoundException("Show " + showId + " not found."));
        if (!show.getStartTime().isAfter(now)) {
            throw new BadRequestException("This show has already started.");
        }

        LocalDateTime expiresAt = now.plusMinutes(HOLD_MINUTES);
        int updated = showSeatRepository.holdSeats(showId, seatIds, user.getId(), expiresAt, now);
        if (updated != seatIds.size()) {
            throw new ConflictException("Selected seats are no longer available.");   // rolls back
        }

        List<ShowSeat> seats = showSeatRepository.findByShowAndIds(showId, seatIds);
        BigDecimal total = seats.stream().map(ShowSeat::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);

        Booking booking = bookingRepository.save(Booking.builder()
                .user(user)
                .show(show)
                .totalAmount(total)
                .status(BookingStatus.PENDING)
                .createdAt(now)
                .build());

        int linked = showSeatRepository.linkSeatsToBooking(booking.getId(), showId, seatIds, user.getId());
        if (linked != seatIds.size()) {
            throw new ConflictException("Could not attach the seats to the booking. Please retry.");
        }

        return new HoldResponse(booking.getId(), expiresAt, total, seatIds);
    }
}
