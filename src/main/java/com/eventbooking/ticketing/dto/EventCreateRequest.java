package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventCreateRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title cannot exceed 200 characters")
    private String title;

    private String description;

    @Size(max = 50, message = "Category name too long")
    private String category;

    @Size(max = 255, message = "Tags too long")
    private String tags;

    @NotNull(message = "Latitude is required")
    private BigDecimal latitude;

    @NotNull(message = "Longitude is required")
    private BigDecimal longitude;

    @Size(max = 200, message = "Location name too long")
    private String locationName;

    @NotNull(message = "Start time is required")
    private LocalDateTime startTime;

    @Min(value = 1, message = "Max capacity must be at least 1")
    private Integer maxCapacity;

    private BigDecimal price;
}