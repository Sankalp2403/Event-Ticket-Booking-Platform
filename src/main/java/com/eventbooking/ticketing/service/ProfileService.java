package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.ProfileRequest;
import com.eventbooking.ticketing.dto.ProfileResponse;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public ProfileResponse get(String email) {
        return ProfileResponse.of(load(email));
    }

    @Transactional
    public ProfileResponse update(String email, ProfileRequest r) {
        User u = load(email);
        u.setName(r.name().trim());
        u.setPhone(r.phone().trim());
        u.setAge(r.age());
        u.setCity(r.city().trim());
        u.setBio(r.bio().trim());
        Set<String> interests = new LinkedHashSet<>();
        for (String i : r.interests()) {
            String v = i.trim().toUpperCase(Locale.ROOT).replace(",", " ");
            if (!v.isEmpty()) interests.add(v);
        }
        u.setInterests(String.join(",", interests));
        u.setEmergencyContactName(blankToNull(r.emergencyContactName()));
        u.setEmergencyContactPhone(blankToNull(r.emergencyContactPhone()));
        return ProfileResponse.of(userRepository.save(u));
    }

    private User load(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
