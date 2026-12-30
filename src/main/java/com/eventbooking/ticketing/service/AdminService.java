package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.*;
import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.entity.Seat;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.entity.Venue;
import com.eventbooking.ticketing.exceptions.BadRequestException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final VenueRepository venueRepository;
    private final SeatRepository seatRepository;
    private final EventRepository eventRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;

    /** Venue and all its seats are created together or not at all. */
    @Transactional
    public VenueResponse createVenue(CreateVenueRequest r) {
        Venue venue = new Venue();
        venue.setName(r.name().trim());
        venue.setCity(r.city().trim());
        venue.setAddress(r.address().trim());
        venue.setLatitude(r.latitude());
        venue.setLongitude(r.longitude());
        venue = venueRepository.save(venue);

        List<Seat> seats = new ArrayList<>();
        for (int i = 0; i < r.rows(); i++) {
            String rowLabel = String.valueOf((char) ('A' + i));
            for (int n = 1; n <= r.seatsPerRow(); n++) {
                Seat seat = new Seat();
                seat.setVenue(venue);
                seat.setRowLabel(rowLabel);
                seat.setSeatNo(n);
                seat.setCategory("STANDARD");
                seats.add(seat);
            }
        }
        // IDENTITY ids stop Hibernate from batching these into one round trip; fine for
        // venues of a few hundred seats.
        seatRepository.saveAll(seats);

        return new VenueResponse(venue.getId(), venue.getName(), venue.getCity(),
                venue.getAddress(), seats.size());
    }

    @Transactional
    public EventResponse createEvent(CreateEventRequest r) {
        Event event = new Event();
        event.setTitle(r.title().trim());
        event.setDescription(r.description());
        event.setCategory(r.category().trim());
        event.setLanguage(r.language());
        event.setDurationMin(r.durationMin());
        return EventResponse.of(eventRepository.save(event));
    }

    /** The show and every one of its show_seats are created in ONE transaction. */
    @Transactional
    public ShowResponse createShow(CreateShowRequest r) {
        // TODO: use one shared Clock for the whole app (timezone decision)
        if (!r.startTime().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Show start time must be in the future.");
        }
        Event event = eventRepository.findById(r.eventId())
                .orElseThrow(() -> new ResourceNotFoundException("Event " + r.eventId() + " not found."));
        Venue venue = venueRepository.findById(r.venueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue " + r.venueId() + " not found."));
        if (seatRepository.countByVenueId(venue.getId()) == 0) {
            throw new BadRequestException("This venue has no seats.");
        }

        Show show = new Show();
        show.setEvent(event);
        show.setVenue(venue);
        show.setStartTime(r.startTime());
        show = showRepository.save(show);

        showSeatRepository.initializeShowSeatsForShow(show.getId(), venue.getId(), r.price());
        return ShowResponse.of(show);
    }
}
