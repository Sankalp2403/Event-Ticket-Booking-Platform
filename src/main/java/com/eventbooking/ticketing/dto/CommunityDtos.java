package com.eventbooking.ticketing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Request and response shapes for the Community page. No entity and no coordinates ever leave the server. */
public final class CommunityDtos {

    private CommunityDtos() { }

    public record EventCard(Long id, String title, String description, String category, String tags,
                            String locationName, LocalDateTime startTime, Integer maxCapacity, Integer rsvpCount,
                            BigDecimal price, String status, String organizer) { }

    /** An approved event near a point. distanceKm is measured to the blurred (about 1 km) spot, never the exact one. */
    public record NearbyEvent(EventCard event, double distanceKm) { }

    /** The exact spot: only for the organizer, admins and people who RSVP'd GOING. */
    public record LocationResponse(Long eventId, String locationName, java.math.BigDecimal latitude, java.math.BigDecimal longitude) { }

    public record SquadCard(Long id, String name, Long eventId, String eventTitle, String locationName,
                            LocalDateTime eventStart, String host, int maxMembers, int memberCount) { }

    /** myRole is HOST, PENDING, ACCEPTED or REJECTED. */
    public record MySquad(SquadCard squad, String myRole) { }

    /** role is HOST or MEMBER. status is ACCEPTED, or PENDING (only the host sees pending people). */
    public record RosterEntry(Long userId, String name, String role, String status, String bio, List<String> interests) { }

    public record SquadDetail(SquadCard squad, String myRole, String me, Long meId, List<RosterEntry> roster) { }

    public record CreateSquadRequest(@NotNull Long eventId,
                                     @NotBlank @Size(max = 100) String name,
                                     @NotNull @Min(2) @Max(20) Integer maxMembers) { }
}
