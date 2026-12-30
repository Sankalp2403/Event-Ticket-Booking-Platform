package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // Find payment record by associated booking ID
    Optional<Payment> findByBookingId(Long bookingId);
}