package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.EventResponse;
import com.eventbooking.ticketing.dto.PageResponse;
import com.eventbooking.ticketing.dto.SeatMapEntry;
import com.eventbooking.ticketing.dto.ShowResponse;
import com.eventbooking.ticketing.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Open to guests (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicController {

    private final CatalogService catalogService;

    @GetMapping("/events")
    public PageResponse<EventResponse> searchEvents(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "9") int size) {
        return catalogService.searchEvents(q, page, size);
    }

    @GetMapping("/events/{eventId}")
    public EventResponse getEvent(@PathVariable Long eventId) {
        return catalogService.getEvent(eventId);
    }

    @GetMapping("/events/{eventId}/shows")
    public List<ShowResponse> showsForEvent(@PathVariable Long eventId) {
        return catalogService.showsForEvent(eventId);
    }

    @GetMapping("/shows/{showId}/seats")
    public List<SeatMapEntry> seatMap(@PathVariable Long showId) {
        return catalogService.seatMap(showId);
    }
}
