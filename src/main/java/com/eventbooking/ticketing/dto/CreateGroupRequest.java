package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.enums.VibeTag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateGroupRequest(
    @NotNull Long showId,
    @NotBlank String title,
    String description,
    @NotNull @Min(2) @Max(8) Integer maxMembers,
    @NotNull VibeTag vibeTag
) {}
