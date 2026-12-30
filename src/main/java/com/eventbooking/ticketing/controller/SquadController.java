package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.SquadMessageRequest;
import com.eventbooking.ticketing.dto.SquadMessageResponse;
import com.eventbooking.ticketing.service.SquadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Thin controller: the user always comes from the JWT, and every rule lives in SquadService. */
@RestController
@RequestMapping("/api/v1/squads")
@RequiredArgsConstructor
public class SquadController {

    private final SquadService squadService;

    @PostMapping("/{squadId}/join")
    public ResponseEntity<Map<String, String>> requestToJoin(Principal principal, @PathVariable Long squadId) {
        squadService.requestToJoinSquad(principal.getName(), squadId);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Join request sent"));
    }

    /** memberId is the USER id of the person who asked to join. */
    @PostMapping("/{squadId}/members/{memberId}/accept")
    public Map<String, String> acceptMember(Principal principal, @PathVariable Long squadId, @PathVariable Long memberId) {
        squadService.acceptMember(principal.getName(), squadId, memberId);
        return Map.of("message", "Member accepted");
    }

    @PostMapping("/{squadId}/members/{memberId}/decline")
    public Map<String, String> declineMember(Principal principal, @PathVariable Long squadId, @PathVariable Long memberId) {
        squadService.declineMember(principal.getName(), squadId, memberId);
        return Map.of("message", "Request declined");
    }

    /** Leave the squad, or withdraw a pending request. The host cannot leave. */
    @PostMapping("/{squadId}/leave")
    public Map<String, String> leave(Principal principal, @PathVariable Long squadId) {
        squadService.leaveSquad(principal.getName(), squadId);
        return Map.of("message", "You left the squad");
    }

    /** Seats for the whole squad at a show, side by side when possible. */
    @GetMapping("/{squadId}/seat-suggestion")
    public com.eventbooking.ticketing.dto.SeatSuggestion seatSuggestion(Principal principal, @PathVariable Long squadId,
                                                                       @RequestParam Long showId) {
        return squadService.suggestSeats(principal.getName(), squadId, showId);
    }

    @PostMapping("/{squadId}/messages")
    public ResponseEntity<SquadMessageResponse> postMessage(Principal principal, @PathVariable Long squadId,
                                                            @Valid @RequestBody SquadMessageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(squadService.postMessage(principal.getName(), squadId, request.message()));
    }

    @GetMapping("/{squadId}/messages")
    public List<SquadMessageResponse> messages(Principal principal, @PathVariable Long squadId,
                                               @RequestParam(required = false)
                                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime after) {
        return squadService.messages(principal.getName(), squadId, after);
    }
}
