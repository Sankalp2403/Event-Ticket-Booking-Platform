package com.eventbooking.ticketing.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatDTO {
    private Long id;
    private String rowLetter;
    private int seatNumber;
    private String status; // 'AVAILABLE', 'HELD', 'BOOKED'
}