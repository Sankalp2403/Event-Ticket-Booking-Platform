package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.BookingResponse;
import com.eventbooking.ticketing.dto.BookingSummary;
import com.eventbooking.ticketing.dto.CancelResponse;
import com.eventbooking.ticketing.dto.HoldRequest;
import com.eventbooking.ticketing.dto.HoldResponse;
import com.eventbooking.ticketing.dto.PaymentRequest;
import com.eventbooking.ticketing.service.BookingService;
import com.eventbooking.ticketing.service.HoldService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

/** The user is ALWAYS taken from the verified JWT (Principal), never from the request. */
@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final HoldService holdService;
    private final BookingService bookingService;

    @PostMapping("/hold")
    public ResponseEntity<HoldResponse> holdSeats(Principal principal, @Valid @RequestBody HoldRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(holdService.holdSeats(principal.getName(), request));
    }

    /**
     * ONE confirm endpoint. The payment body is optional: the checkout page sends it, and clients
     * that don't can still confirm. (Two methods on the same URL make Spring fail every request
     * with "Ambiguous handler methods".)
     */
    @PostMapping("/{id}/confirm")
    public BookingResponse confirm(Principal principal, @PathVariable Long id,
                                   @Valid @RequestBody(required = false) PaymentRequest payment) {
        return bookingService.confirm(principal.getName(), id, payment);
    }

    @PostMapping("/{id}/cancel")
    public CancelResponse cancel(Principal principal, @PathVariable Long id) {
        return bookingService.cancel(principal.getName(), id);
    }

    @GetMapping("/me")
    public List<BookingSummary> myBookings(Principal principal) {
        return bookingService.myBookings(principal.getName());
    }
}
