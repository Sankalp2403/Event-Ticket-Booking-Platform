package com.eventbooking.ticketing.controller;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.eventbooking.ticketing.dto.CommunityDtos.CreateSquadRequest;
import com.eventbooking.ticketing.dto.CommunityDtos.EventCard;
import com.eventbooking.ticketing.dto.CommunityDtos.MySquad;
import com.eventbooking.ticketing.dto.CommunityDtos.SquadCard;
import com.eventbooking.ticketing.dto.CommunityDtos.SquadDetail;
import com.eventbooking.ticketing.dto.CreateCommunityEventRequest;
import com.eventbooking.ticketing.service.CommunityHubService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** Everything the Community page needs that the existing Community and Squad controllers do not offer. */
@RestController
@RequiredArgsConstructor
public class CommunityHubController {

    private final CommunityHubService hub;

    // ---- public

    @GetMapping("/api/v1/public/community/events")
    public List<EventCard> events() {
        return hub.upcomingEvents();
    }

    /** Approved events near a point (positions are blurred). lat, lng and radiusKm (default 10) come from the query. */
    @GetMapping("/api/v1/public/community/events/nearby")
    public List<com.eventbooking.ticketing.dto.CommunityDtos.NearbyEvent> nearby(@RequestParam double lat, @RequestParam double lng,
                                                                                 @RequestParam(defaultValue = "10") double radiusKm) {
        return hub.nearbyEvents(lat, lng, radiusKm);
    }

    @GetMapping("/api/v1/public/community/squads")
    public List<SquadCard> squads() {
        return hub.openSquads();
    }

    // ---- signed-in users (the user always comes from the JWT)

    @PostMapping("/api/v1/community/events")
    public ResponseEntity<EventCard> createEvent(Principal principal,
                                                 @Valid @RequestBody CreateCommunityEventRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(hub.createEvent(principal.getName(), request));
    }

    /** The exact spot of an event: organizer, admins and GOING guests only (403 for everyone else). */
    @GetMapping("/api/v1/community/events/{eventId}/location")
    public com.eventbooking.ticketing.dto.CommunityDtos.LocationResponse exactLocation(Principal principal,
                                                                                       @PathVariable("eventId") Long eventId) {
        return hub.exactLocation(principal.getName(), eventId);
    }

    @GetMapping("/api/v1/community/rsvps/mine")
    public List<Long> myRsvps(Principal principal) {
        return hub.myGoingEventIds(principal.getName());
    }

    @PostMapping("/api/v1/community/squads")
    public ResponseEntity<SquadCard> createSquad(Principal principal, @Valid @RequestBody CreateSquadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(hub.createSquad(principal.getName(), request));
    }

    @GetMapping("/api/v1/community/squads/mine")
    public List<MySquad> mySquads(Principal principal) {
        return hub.mySquads(principal.getName());
    }

    @GetMapping("/api/v1/community/squads/{squadId}")
    public SquadDetail squad(Principal principal, @PathVariable("squadId") Long squadId) {
        return hub.squadDetail(principal.getName(), squadId);
    }

    // ---- admin

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/community/events/pending")
    public List<EventCard> pending() {
        return hub.pendingEvents();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/community/events/{eventId}/reject")
    public EventCard reject(@PathVariable("eventId") Long eventId,
                            @RequestBody(required = false) java.util.Map<String, String> body) {
        return hub.rejectEvent(eventId, body == null ? null : body.get("reason"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/community/events/{eventId}/approve")
    public EventCard approve(@PathVariable("eventId") Long eventId) {
        return hub.approveEvent(eventId);
    }
}
