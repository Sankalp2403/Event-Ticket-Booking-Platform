package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.enums.EventType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class EventCreationRequest {

    @NotBlank(message = "Event title is mandatory")
    private String title;

    private String description;

    @NotNull(message = "Event type is mandatory")
    private EventType eventType;

    @NotNull(message = "Event start time is mandatory")
    @Future(message = "Event date must be in the future")
    private LocalDateTime eventDate;

    @NotBlank(message = "Location/Venue is mandatory")
    private String location;
    
    private int capacity;
}