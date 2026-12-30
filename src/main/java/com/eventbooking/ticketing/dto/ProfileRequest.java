package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** What the Profile page sends. The user always comes from the JWT, never from this body. */
public record ProfileRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Pattern(regexp = "^\\+?[0-9][0-9 \\-]{6,18}$", message = "Enter a valid phone number, e.g. +91 98765 43210") String phone,
        @NotNull @Min(value = 13, message = "You must be at least 13") @Max(100) Integer age,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(min = 10, max = 500, message = "Tell us a little about yourself (10 to 500 characters)") String bio,
        @NotEmpty(message = "Pick at least one interest") @Size(max = 12) List<@NotBlank @Size(max = 30) String> interests,
        @Size(max = 100) String emergencyContactName,
        @Pattern(regexp = "^$|^\\+?[0-9][0-9 \\-]{6,18}$", message = "Enter a valid phone number") String emergencyContactPhone
) {}
