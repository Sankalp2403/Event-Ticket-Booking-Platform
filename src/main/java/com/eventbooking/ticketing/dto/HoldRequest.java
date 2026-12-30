package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class HoldRequest {
    @NotNull(message = "Show ID is required")
    private Long showId;

    @NotEmpty(message = "Seat IDs cannot be empty")
    @Size(min = 1, max = 6, message = "You can hold between 1 and 6 seats at a time")
    private List<Long> seatIds;
}