package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.ProfileRequest;
import com.eventbooking.ticketing.dto.ProfileResponse;
import com.eventbooking.ticketing.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

/** The signed-in user's own profile. The user always comes from the JWT. */
@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping
    public ProfileResponse me(Principal principal) {
        return profileService.get(principal.getName());
    }

    @PutMapping
    public ProfileResponse save(Principal principal, @Valid @RequestBody ProfileRequest request) {
        return profileService.update(principal.getName(), request);
    }
}
