package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.enums.ReportTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ReportRequest(
        @NotNull ReportTargetType targetType,
        @NotNull Long targetId,
        @NotBlank @Pattern(regexp = "SPAM|HARASSMENT|UNSAFE|FAKE|OTHER", message = "Reason must be SPAM, HARASSMENT, UNSAFE, FAKE or OTHER") String reason,
        @Size(max = 500) String details
) { }
