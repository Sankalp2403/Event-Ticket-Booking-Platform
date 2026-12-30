package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.*;
import com.eventbooking.ticketing.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin controller: validation in, DTO out. All logic and transactions live in AdminService. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @PostMapping("/venues")
    public ResponseEntity<VenueResponse> createVenue(@RequestBody @Valid CreateVenueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createVenue(request));
    }

    @PostMapping("/events")
    public ResponseEntity<EventResponse> createEvent(@RequestBody @Valid CreateEventRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createEvent(request));
    }

    @PostMapping("/shows")
    public ResponseEntity<ShowResponse> createShow(@RequestBody @Valid CreateShowRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createShow(request));
    }
}
