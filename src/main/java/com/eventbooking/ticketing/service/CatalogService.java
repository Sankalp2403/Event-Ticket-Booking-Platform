package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.EventResponse;
import com.eventbooking.ticketing.dto.PageResponse;
import com.eventbooking.ticketing.dto.SeatMapEntry;
import com.eventbooking.ticketing.dto.ShowResponse;
import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.enums.ShowStatus;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.EventRepository;
import com.eventbooking.ticketing.repository.ShowRepository;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Public, read-only queries. Everything returned is a DTO. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogService {

    private static final int MAX_PAGE_SIZE = 50;

    private final EventRepository eventRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final Clock clock;

    public PageResponse<EventResponse> searchEvents(String q, int page, int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by("id").descending());

        Page<Event> result = (q == null || q.isBlank())
                ? eventRepository.findAll(pageable)
                : eventRepository.searchByTitleOrVenue(q.trim(), pageable);

        // one extra query for the whole page: upcoming shows (with venues) grouped by event
        List<Long> ids = result.getContent().stream().map(Event::getId).toList();
        Map<Long, List<Show>> showsByEvent = ids.isEmpty() ? Map.of()
                : showRepository.findUpcomingByEventIds(ids, LocalDateTime.now(clock), ShowStatus.CANCELLED).stream()
                        .collect(Collectors.groupingBy(s -> s.getEvent().getId()));
        return PageResponse.of(result.map(e -> EventResponse.of(e, showsByEvent.getOrDefault(e.getId(), List.of()))));
    }

    public EventResponse getEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .map(EventResponse::of)
                .orElseThrow(() -> new ResourceNotFoundException("Event " + eventId + " not found."));
    }

    public List<ShowResponse> showsForEvent(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ResourceNotFoundException("Event " + eventId + " not found.");
        }
        return showRepository.findByEventIdWithVenue(eventId).stream()
                .map(ShowResponse::of)
                .toList();
    }

    public List<SeatMapEntry> seatMap(Long showId) {
        if (!showRepository.existsById(showId)) {
            throw new ResourceNotFoundException("Show " + showId + " not found.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        return showSeatRepository.findSeatMap(showId).stream()
                .map(ss -> SeatMapEntry.of(ss, now))
                .toList();
    }
}
