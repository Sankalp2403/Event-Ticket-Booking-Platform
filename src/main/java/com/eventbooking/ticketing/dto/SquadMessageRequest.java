package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SquadMessageRequest(@NotBlank @Size(max = 500) String message) {}
