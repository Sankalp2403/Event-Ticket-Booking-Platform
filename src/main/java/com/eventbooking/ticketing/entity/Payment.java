package com.eventbooking.ticketing.entity;

import com.eventbooking.ticketing.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(length = 100)
    private String reference;

    // NEW: how much was paid back on cancellation (NULL = nothing refunded).
    // Needs: ALTER TABLE payments ADD COLUMN refund_amount DECIMAL(10,2) NULL;
    @Column(name = "refund_amount", precision = 10, scale = 2)
    private BigDecimal refundAmount;
}
