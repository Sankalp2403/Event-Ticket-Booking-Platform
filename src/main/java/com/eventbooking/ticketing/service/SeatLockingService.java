package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.SeatStatus;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SeatLockingService {

    private final ShowSeatRepository showSeatRepository;
    private final UserRepository userRepository;

    private static final int LOCK_DURATION_MINUTES = 10;

    @Transactional
    public List<ShowSeat> lockSeats(Long showId, List<Long> seatIds, Long userId) {
        List<ShowSeat> seats = showSeatRepository.findAllByIdsWithPessimisticLock(showId, seatIds);

        if (seats.size() != seatIds.size()) {
            throw new RuntimeException("One or more selected seats do not exist for this show.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        LocalDateTime now = LocalDateTime.now();

        for (ShowSeat seat : seats) {
            boolean isAvailable = seat.getStatus() == SeatStatus.AVAILABLE;
            boolean isExpiredLock = seat.getStatus() == SeatStatus.HELD 
                    && seat.getHeldUntil() != null 
                    && seat.getHeldUntil().isBefore(now);

            if (!isAvailable && !isExpiredLock) {
                throw new RuntimeException("Seat ID " + seat.getId() + " is already held or booked.");
            }
        }

        LocalDateTime expiryTime = now.plusMinutes(LOCK_DURATION_MINUTES);
        for (ShowSeat seat : seats) {
            seat.setStatus(SeatStatus.HELD);
            seat.setHeldBy(user);
            seat.setHeldUntil(expiryTime);
        }

        return showSeatRepository.saveAll(seats);
    }
}