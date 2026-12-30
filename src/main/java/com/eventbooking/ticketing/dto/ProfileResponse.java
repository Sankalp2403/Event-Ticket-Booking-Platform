package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.User;

import java.util.Arrays;
import java.util.List;

public record ProfileResponse(Long id, String name, String email, String phone, Integer age, String city, String bio,
                              List<String> interests, String emergencyContactName, String emergencyContactPhone,
                              boolean profileComplete) {

    public static ProfileResponse of(User u) {
        return new ProfileResponse(u.getId(), u.getName(), u.getEmail(), u.getPhone(), u.getAge(), u.getCity(),
                u.getBio(), splitInterests(u.getInterests()), u.getEmergencyContactName(),
                u.getEmergencyContactPhone(), isComplete(u));
    }

    /** The fields the Profile page marks as required. */
    public static boolean isComplete(User u) {
        return notBlank(u.getPhone()) && u.getAge() != null && notBlank(u.getCity()) && notBlank(u.getBio())
                && !splitInterests(u.getInterests()).isEmpty();
    }

    public static List<String> splitInterests(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
