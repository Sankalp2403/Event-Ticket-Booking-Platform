package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.CommunityDtos.LocationResponse;
import com.eventbooking.ticketing.dto.CommunityDtos.NearbyEvent;
import com.eventbooking.ticketing.enums.NotificationType;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ForbiddenException;
import java.util.Comparator;

import com.eventbooking.ticketing.dto.CommunityDtos.CreateSquadRequest;
import com.eventbooking.ticketing.dto.CommunityDtos.EventCard;
import com.eventbooking.ticketing.dto.CommunityDtos.MySquad;
import com.eventbooking.ticketing.dto.CommunityDtos.RosterEntry;
import com.eventbooking.ticketing.dto.CommunityDtos.SquadCard;
import com.eventbooking.ticketing.dto.CommunityDtos.SquadDetail;
import com.eventbooking.ticketing.dto.CreateCommunityEventRequest;
import com.eventbooking.ticketing.dto.ProfileResponse;
import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Rsvp;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.SquadMember;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.Role;
import com.eventbooking.ticketing.enums.RsvpStatus;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ForbiddenException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.RsvpRepository;
import com.eventbooking.ticketing.repository.SquadMemberRepository;
import com.eventbooking.ticketing.repository.SquadRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Read and create operations for the Community page. The rules that change squad membership
 * (join, accept, decline, chat) stay in SquadService; RSVP stays in RsvpService.
 */
@Service
@RequiredArgsConstructor
public class CommunityHubService {

    private final CommunityEventRepository eventRepository;
    private final SquadRepository squadRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final RsvpRepository rsvpRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final NotificationService notificationService;

    // ------------------------------------------------------------------ events

    @Transactional(readOnly = true)
    public List<EventCard> upcomingEvents() {
        return eventRepository
                .findByStatusAndStartTimeAfterOrderByStartTimeAsc(CommunityEventStatus.APPROVED, now())
                .stream().map(this::card).toList();
    }

    @Transactional(readOnly = true)
    public List<EventCard> pendingEvents() {
        return eventRepository.findByStatusOrderByStartTimeAsc(CommunityEventStatus.PENDING_APPROVAL)
                .stream().map(this::card).toList();
    }

    /** Admins publish straight away; everyone else waits for an admin to approve. */
    @Transactional
    public EventCard createEvent(String email, CreateCommunityEventRequest r) {
        User user = loadUser(email);
        if (!r.startTime().isAfter(now())) {
            throw new BadRequestException("The start time must be in the future.");
        }
        if (r.maxCapacity() != null && r.maxCapacity() < 1) {
            throw new BadRequestException("Capacity must be at least 1, or left empty for no limit.");
        }
        if (r.price().signum() < 0) {
            throw new BadRequestException("The price cannot be negative.");
        }
        if (r.title().trim().length() > 200 || tooLong(r.category(), 50) || tooLong(r.tags(), 255)
                || tooLong(r.locationName(), 200)) {
            throw new BadRequestException("A field is too long: title 200, category 50, tags 255, location 200 characters.");
        }
        CommunityEvent saved = eventRepository.save(CommunityEvent.builder()
                .organizer(user)
                .title(r.title().trim())
                .description(r.description())
                .category(r.category())
                .tags(r.tags())
                .latitude(r.latitude())
                .longitude(r.longitude())
                .locationName(r.locationName())
                .startTime(r.startTime())
                .maxCapacity(r.maxCapacity())
                .price(r.price())
                .status(user.getRole() == Role.ADMIN ? CommunityEventStatus.APPROVED : CommunityEventStatus.PENDING_APPROVAL)
                .build());
        return card(saved);
    }

    @Transactional
    public EventCard approveEvent(Long eventId) {
        CommunityEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
        if (event.getStatus() != CommunityEventStatus.PENDING_APPROVAL) {
            throw new ConflictException("This event is not waiting for approval.");
        }
        event.setStatus(CommunityEventStatus.APPROVED);
        notificationService.send(event.getOrganizer().getId(), NotificationType.EVENT_APPROVED,
                "Your event \"" + event.getTitle() + "\" was approved and is now live.", "/community");
        return card(event);
    }

    /** Admin says no. The organizer is told, with the reason if one was given. */
    @Transactional
    public EventCard rejectEvent(Long eventId, String reason) {
        CommunityEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
        if (event.getStatus() != CommunityEventStatus.PENDING_APPROVAL) {
            throw new ConflictException("This event is not waiting for approval.");
        }
        event.setStatus(CommunityEventStatus.REJECTED);
        String why = reason == null || reason.isBlank() ? "" : " Reason: " + reason.trim();
        notificationService.send(event.getOrganizer().getId(), NotificationType.EVENT_REJECTED,
                "Your event \"" + event.getTitle() + "\" was not approved." + why, "/community");
        return card(event);
    }

    /** Approved, upcoming events within radiusKm of a point, nearest first. Positions are blurred, so are the distances. */
    @Transactional(readOnly = true)
    public List<NearbyEvent> nearbyEvents(double lat, double lng, double radiusKm) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new BadRequestException("Latitude or longitude is out of range.");
        }
        double r = Math.min(Math.max(radiusKm, 0.5), 200);
        double dLat = r / 111.0, dLng = r / (111.0 * Math.max(0.01, Math.cos(Math.toRadians(lat))));
        List<NearbyEvent> out = new ArrayList<>();
        for (CommunityEvent e : eventRepository.findEventsInBoundingBox(CommunityEventStatus.APPROVED,
                BigDecimal.valueOf(lat - dLat), BigDecimal.valueOf(lat + dLat),
                BigDecimal.valueOf(lng - dLng), BigDecimal.valueOf(lng + dLng))) {
            if (!e.getStartTime().isAfter(now())) continue;
            double d = Geo.km(lat, lng, Geo.blur(e.getLatitude().doubleValue()), Geo.blur(e.getLongitude().doubleValue()));
            if (d <= r) out.add(new NearbyEvent(card(e), Geo.round1(d)));
        }
        out.sort(Comparator.comparingDouble(NearbyEvent::distanceKm));
        return out;
    }

    /**
     * The privacy rule: the public pages only ever show a place name (and the map a blurred area). The exact
     * coordinates go to the organizer, to admins, and to people whose RSVP is GOING. Anyone else gets 403.
     */
    @Transactional(readOnly = true)
    public LocationResponse exactLocation(String email, Long eventId) {
        User user = loadUser(email);
        CommunityEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
        boolean organizer = event.getOrganizer().getId().equals(user.getId());
        boolean admin = user.getRole() == Role.ADMIN;
        boolean going = rsvpRepository.findByEventIdAndUserId(eventId, user.getId())
                .map(r -> r.getStatus() == RsvpStatus.GOING).orElse(false);
        if (!organizer && !admin && !going) {
            throw new ForbiddenException("The exact location is shared with people who have RSVP'd to this event.");
        }
        return new LocationResponse(event.getId(), event.getLocationName(), event.getLatitude(), event.getLongitude());
    }

    @Transactional(readOnly = true)
    public List<Long> myGoingEventIds(String email) {
        User user = loadUser(email);
        List<Long> ids = new ArrayList<>();
        for (Rsvp r : rsvpRepository.findByUserIdAndStatus(user.getId(), RsvpStatus.GOING)) {
            ids.add(r.getEvent().getId());
        }
        return ids;
    }

    // ------------------------------------------------------------------ squads

    /** Squads for events that have not started yet, newest first. */
    @Transactional(readOnly = true)
    public List<SquadCard> openSquads() {
        return squadRepository.findByEventStartTimeAfterOrderByCreatedAtDesc(now())
                .stream().map(this::squadCard).toList();
    }

    @Transactional
    public SquadCard createSquad(String email, CreateSquadRequest r) {
        User user = loadUser(email);
        CommunityEvent event = eventRepository.findById(r.eventId())
                .orElseThrow(() -> new ResourceNotFoundException("Event " + r.eventId() + " not found."));
        if (event.getStatus() != CommunityEventStatus.APPROVED) {
            throw new BadRequestException("Squads can only be created for approved events.");
        }
        if (!event.getStartTime().isAfter(now())) {
            throw new BadRequestException("This event has already started.");
        }
        Squad saved = squadRepository.save(Squad.builder()
                .name(r.name().trim())
                .event(event)
                .host(user)
                .maxMembers(r.maxMembers())
                .build());
        return squadCard(saved);
    }

    @Transactional(readOnly = true)
    public List<MySquad> mySquads(String email) {
        User user = loadUser(email);
        Map<Long, MySquad> out = new LinkedHashMap<>();
        for (Squad s : squadRepository.findByHostId(user.getId())) {
            out.put(s.getId(), new MySquad(squadCard(s), "HOST"));
        }
        for (SquadMember m : squadMemberRepository.findByUserId(user.getId())) {
            Squad s = m.getSquad();
            out.putIfAbsent(s.getId(), new MySquad(squadCard(s), m.getStatus().name()));
        }
        return new ArrayList<>(out.values());
    }

    /** Roster for the host and accepted members. Only the host also sees pending requests. */
    @Transactional(readOnly = true)
    public SquadDetail squadDetail(String email, Long squadId) {
        User user = loadUser(email);
        Squad squad = squadRepository.findById(squadId)
                .orElseThrow(() -> new ResourceNotFoundException("Squad " + squadId + " not found."));
        boolean host = squad.getHost().getId().equals(user.getId());
        Optional<SquadMember> mine = squadMemberRepository.findBySquadIdAndUserId(squadId, user.getId());
        String myRole = host ? "HOST" : mine.map(m -> m.getStatus().name()).orElse("NONE");
        if (!host && !"ACCEPTED".equals(myRole)) {
            throw new ForbiddenException("Only squad members can see the roster.");
        }
        List<RosterEntry> roster = new ArrayList<>();
        roster.add(new RosterEntry(squad.getHost().getId(), squad.getHost().getName(), "HOST", "ACCEPTED",
                squad.getHost().getBio(), ProfileResponse.splitInterests(squad.getHost().getInterests())));
        for (SquadMember m : squadMemberRepository.findBySquadId(squadId)) {
            boolean show = m.getStatus() == SquadMemberStatus.ACCEPTED
                    || (host && m.getStatus() == SquadMemberStatus.PENDING);
            if (show) {
                roster.add(new RosterEntry(m.getUser().getId(), m.getUser().getName(), "MEMBER", m.getStatus().name(),
                        m.getUser().getBio(), ProfileResponse.splitInterests(m.getUser().getInterests())));
            }
        }
        return new SquadDetail(squadCard(squad), myRole, user.getName(), user.getId(), roster);
    }

    // ------------------------------------------------------------------ helpers

    private static boolean tooLong(String s, int max) {
        return s != null && s.length() > max;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private User loadUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private EventCard card(CommunityEvent e) {
        return new EventCard(e.getId(), e.getTitle(), e.getDescription(), e.getCategory(), e.getTags(),
                e.getLocationName(), e.getStartTime(), e.getMaxCapacity(), e.getRsvpCount(), e.getPrice(),
                e.getStatus().name(), e.getOrganizer().getName());
    }

    private SquadCard squadCard(Squad s) {
        CommunityEvent e = s.getEvent();
        return new SquadCard(s.getId(), s.getName(), e.getId(), e.getTitle(), e.getLocationName(),
                e.getStartTime(), s.getHost().getName(), s.getMaxMembers(), s.getCurrentMemberCount());
    }
}
