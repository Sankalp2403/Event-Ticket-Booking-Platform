package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.Role;

public record UserResponse(
    Long id,
    String name,
    String email,
    Role role,
    boolean verified,
    boolean trustedOrganizer,
    String bio
) {

    public static String of(User host) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'of'");
    }}
