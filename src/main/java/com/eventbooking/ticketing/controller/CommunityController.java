package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.RsvpResponse;
import com.eventbooking.ticketing.service.RsvpService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/community/events")
@RequiredArgsConstructor
public class CommunityController {

    private final RsvpService rsvpService;

    @PostMapping("/{eventId}/rsvp")
    public ResponseEntity<RsvpResponse> rsvp(Principal principal, @PathVariable Long eventId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rsvpService.rsvp(principal.getName(), eventId));
    }

    @DeleteMapping("/{eventId}/rsvp")
    public RsvpResponse cancel(Principal principal, @PathVariable Long eventId) {
        return rsvpService.cancelRsvp(principal.getName(), eventId);
    }
}
