package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.enums.TimeSlot;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * venues, slots and nextShow come from the event's upcoming shows (empty / null when there are none),
 * so the Explore page can filter by time slot and show where and when without an extra request per event.
 */
public record EventResponse(Long id, String title, String description, String category,
                            String language, Integer durationMin,
                            List<String> venues, List<String> slots, LocalDateTime nextShow) {

    public static EventResponse of(Event e) {
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(), e.getCategory(),
                e.getLanguage(), e.getDurationMin(), List.of(), List.of(), null);
    }

    public static EventResponse of(Event e, List<Show> upcomingShows) {
        List<String> venues = upcomingShows.stream().map(s -> s.getVenue().getName()).distinct().toList();
        List<String> slots = upcomingShows.stream()
                .map(s -> TimeSlot.of(s.getStartTime().toLocalTime()))
                .distinct().sorted(Comparator.naturalOrder()).map(Enum::name).toList();
        LocalDateTime next = upcomingShows.stream().map(Show::getStartTime).min(Comparator.naturalOrder()).orElse(null);
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(), e.getCategory(),
                e.getLanguage(), e.getDurationMin(), venues, slots, next);
    }
}
