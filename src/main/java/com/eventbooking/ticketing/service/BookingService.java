package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.BookingResponse;
import com.eventbooking.ticketing.dto.BookingSummary;
import com.eventbooking.ticketing.dto.CancelResponse;
import com.eventbooking.ticketing.dto.PaymentRequest;
import com.eventbooking.ticketing.entity.Booking;
import com.eventbooking.ticketing.entity.Payment;
import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.BookingStatus;
import com.eventbooking.ticketing.enums.PaymentStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ForbiddenException;
import com.eventbooking.ticketing.exceptions.HoldExpiredException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.BookingRepository;
import com.eventbooking.ticketing.repository.PaymentRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import com.eventbooking.ticketing.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final ShowSeatRepository showSeatRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final NotificationService notificationService;

    /**
     * Pay (mock) and confirm a PENDING booking.
     * Race-proof: the PENDING -> CONFIRMED UPDATE is the gate, so of two simultaneous confirms
     * only one gets a row count of 1. If a hold ran out we throw 410, which rolls the whole
     * transaction back (the booking stays PENDING; the expiry job cleans it up).
     */
    @Transactional
    public BookingResponse confirm(String email, Long bookingId) {
        return confirm(email, bookingId, null);
    }

    /**
     * Same as above, with the checkout form's payment details. The amount must match the booking
     * total exactly, so a tampered request cannot pay less. The reference is generated here, never
     * taken from the client.
     */
    @Transactional
    public BookingResponse confirm(String email, Long bookingId, PaymentRequest payment) {
        User user = loadUser(email);
        Booking booking = loadOwnedBooking(bookingId, user);          // 404 / 403
        LocalDateTime now = LocalDateTime.now(clock);

        String method = "MOCK";
        if (payment != null) {
            if (payment.getAmount().compareTo(booking.getTotalAmount()) != 0) {
                throw new BadRequestException("The payment amount does not match the booking total of "
                        + booking.getTotalAmount() + ".");
            }
            method = normaliseMethod(payment.getPaymentMethod());
        }

        if (bookingRepository.transition(bookingId, user.getId(),
                BookingStatus.PENDING, BookingStatus.CONFIRMED) != 1) {
            throw new ConflictException("Booking is " + booking.getStatus()
                    + "; only a PENDING booking can be confirmed.");
        }

        long expected = showSeatRepository.countByBookingId(bookingId);
        int booked = showSeatRepository.markBooked(bookingId, user.getId(), now);
        if (expected == 0 || booked != expected) {
            throw new HoldExpiredException("Your hold has expired. Please select your seats again.");
        }

        // The persistence context was cleared by the bulk updates, so reload the fresh state
        Booking confirmed = bookingRepository.findByIdWithShow(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        // Mock payment: always succeeds. The unique key on payments.booking_id blocks a second one.
        paymentRepository.save(Payment.builder()
                .booking(confirmed)
                .amount(confirmed.getTotalAmount())
                .status(PaymentStatus.COMPLETED)
                .reference(method + "-REF-" + UUID.randomUUID())
                .build());

        List<ShowSeat> seats = showSeatRepository.findByBookingIdOrderById(bookingId);
        notificationService.send(confirmed.getUser().getId(), com.eventbooking.ticketing.enums.NotificationType.BOOKING_CONFIRMED,
                "Booking #" + confirmed.getId() + " is confirmed: " + seats.size() + (seats.size() == 1 ? " seat" : " seats")
                        + " for " + confirmed.getShow().getEvent().getTitle() + ".", "/bookings");
        return BookingResponse.of(confirmed, seats);
    }

    /** Cancel a CONFIRMED booking, free its seats and record the refund. */
    @Transactional
    public CancelResponse cancel(String email, Long bookingId) {
        User user = loadUser(email);
        Booking booking = loadOwnedBooking(bookingId, user);          // 404 / 403
        LocalDateTime now = LocalDateTime.now(clock);

        Duration untilShow = Duration.between(now, booking.getShow().getStartTime());
        int percent = RefundCalculator.refundPercent(untilShow);
        if (percent == 0) {
            throw new BadRequestException("Too late to cancel: the show starts in under 2 hours.");
        }

        if (bookingRepository.transition(bookingId, user.getId(),
                BookingStatus.CONFIRMED, BookingStatus.CANCELLED) != 1) {
            throw new ConflictException("Booking is " + booking.getStatus()
                    + "; only a CONFIRMED booking can be cancelled.");
        }

        showSeatRepository.releaseSeatsOfBooking(bookingId);

        BigDecimal refund = RefundCalculator.refundAmount(booking.getTotalAmount(), percent);
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found for this booking."));
        payment.setRefundAmount(refund);
        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);

        return new CancelResponse(bookingId, BookingStatus.CANCELLED.name(), percent, refund);
    }

    @Transactional(readOnly = true)
    public List<BookingSummary> myBookings(String email) {
        User user = loadUser(email);
        return bookingRepository.findMyBookings(user.getId()).stream()
                .map(BookingSummary::of)
                .toList();
    }

    // ---------- helpers ----------
    private User loadUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private Booking loadOwnedBooking(Long bookingId, User user) {
        Booking booking = bookingRepository.findByIdWithShow(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking " + bookingId + " not found."));
        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("This booking belongs to another user.");
        }
        return booking;
    }

    private static final Set<String> PAYMENT_METHODS = Set.of("UPI", "CREDIT_CARD", "NET_BANKING");

    private static String normaliseMethod(String raw) {
        String method = raw == null ? "" : raw.trim().toUpperCase();
        if (!PAYMENT_METHODS.contains(method)) {
            throw new BadRequestException("Unsupported payment method. Use one of " + PAYMENT_METHODS + ".");
        }
        return method;
    }
}
