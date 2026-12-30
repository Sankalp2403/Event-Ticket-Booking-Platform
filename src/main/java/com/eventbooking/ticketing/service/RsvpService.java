package com.eventbooking.ticketing.service;
import com.eventbooking.ticketing.dto.RsvpResponse;
import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Rsvp;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.RsvpStatus;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.RsvpRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
@Service
@RequiredArgsConstructor
public class RsvpService {
    private final CommunityEventRepository eventRepository;
    private final RsvpRepository rsvpRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final RateLimiter rateLimiter;
    /**
     * RSVP as GOING. Two steps in ONE transaction:
     *   1. the atomic capacity gate (a single conditional UPDATE decides whether there is room)
     *   2. record WHO is going
     * If step 2 fails (for example the same user double-clicks and hits the unique key), the whole
     * transaction rolls back, including the counter, so the count never drifts away from the rows.
     */
    @Transactional
    public RsvpResponse rsvp(String email, Long eventId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        rateLimiter.check("rsvp:" + user.getId(), 20, 60, "You are RSVPing too quickly. Please wait a minute.");
        CommunityEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
        if (event.getStatus() != CommunityEventStatus.APPROVED) {
            throw new BadRequestException("This event is not open for RSVPs.");
        }
        if (!event.getStartTime().isAfter(LocalDateTime.now(clock))) {
            throw new BadRequestException("This event has already started.");
        }
        Optional<Rsvp> existing = rsvpRepository.findByEventIdAndUserId(eventId, user.getId());
        if (existing.isPresent() && existing.get().getStatus() == RsvpStatus.GOING) {
            throw new ConflictException("You have already RSVP'd to this event.");
        }
        if (eventRepository.incrementRsvpCountIfSpaceAvailable(eventId) == 0) {
            throw new ConflictException("This event is full.");          // rolls back, nothing changed
        }
        Rsvp rsvp = existing.orElseGet(() -> Rsvp.builder()
                .event(eventRepository.getReferenceById(eventId))
                .user(userRepository.getReferenceById(user.getId()))
                .build());
        rsvp.setStatus(RsvpStatus.GOING);
        rsvpRepository.save(rsvp);
        return snapshot(eventId, RsvpStatus.GOING);
    }
    @Transactional
    public RsvpResponse cancelRsvp(String email, Long eventId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        // GOING -> CANCELLED is the gate: a double-click can only free the spot once
        if (rsvpRepository.transition(eventId, user.getId(), RsvpStatus.GOING, RsvpStatus.CANCELLED) != 1) {
            throw new ResourceNotFoundException("You have no active RSVP for this event.");
        }
        eventRepository.decrementRsvpCount(eventId);
        return snapshot(eventId, RsvpStatus.CANCELLED);
    }
    private RsvpResponse snapshot(Long eventId, RsvpStatus status) {
        CommunityEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
        return new RsvpResponse(eventId, status.name(), event.getRsvpCount(), event.getMaxCapacity());
    }
}
