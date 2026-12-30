package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.ProfileResponse;
import com.eventbooking.ticketing.dto.Recommendation;
import com.eventbooking.ticketing.entity.Booking;
import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.entity.Rsvp;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.BookingStatus;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.RsvpStatus;
import com.eventbooking.ticketing.enums.ShowStatus;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.BookingRepository;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.RsvpRepository;
import com.eventbooking.ticketing.repository.ShowRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * "Because you went to..." recommendations. Signals, strongest first: categories of events the user attended
 * (confirmed bookings and community RSVPs for events that already happened), the interests on their profile,
 * then how soon and how near the event is. Events the user already has a ticket or RSVP for are left out.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int LIMIT = 8;

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final RsvpRepository rsvpRepository;
    private final ShowRepository showRepository;
    private final CommunityEventRepository communityEventRepository;
    private final Clock clock;

    public List<Recommendation> forUser(String email, Double lat, Double lng) {
        User user = userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        LocalDateTime now = LocalDateTime.now(clock);

        // ---- what the user has done
        Map<String, Integer> attended = new HashMap<>();   // category -> events attended
        Map<String, Integer> languages = new HashMap<>();
        Set<Long> haveTicketedTicket = new HashSet<>();
        Set<Long> haveCommunityRsvp = new HashSet<>();
        for (Booking b : bookingRepository.findMyBookings(user.getId())) {
            if (b.getStatus() != BookingStatus.CONFIRMED) continue;
            Show s = b.getShow();
            Event e = s.getEvent();
            if (s.getStartTime().isBefore(now)) {
                attended.merge(norm(e.getCategory()), 1, Integer::sum);
                if (e.getLanguage() != null) languages.merge(e.getLanguage(), 1, Integer::sum);
            } else {
                haveTicketedTicket.add(e.getId());
            }
        }
        for (Rsvp r : rsvpRepository.findByUserIdAndStatus(user.getId(), RsvpStatus.GOING)) {
            CommunityEvent c = r.getEvent();
            if (c.getStartTime().isBefore(now)) attended.merge(norm(c.getCategory()), 1, Integer::sum);
            else haveCommunityRsvp.add(c.getId());
        }
        Set<String> interests = new HashSet<>();
        for (String i : ProfileResponse.splitInterests(user.getInterests())) interests.add(norm(i));
        boolean hasLocation = lat != null && lng != null;

        List<Recommendation> scored = new ArrayList<>();
        List<Recommendation> fallback = new ArrayList<>();

        // ---- ticketed events: the earliest upcoming show of each event is the one we describe
        Map<Long, Show> next = new LinkedHashMap<>();
        for (Show s : showRepository.findAllUpcoming(now, ShowStatus.CANCELLED)) next.putIfAbsent(s.getEvent().getId(), s);
        for (Show s : next.values()) {
            Event e = s.getEvent();
            if (haveTicketedTicket.contains(e.getId())) continue;
            Double d = hasLocation && s.getVenue().getLatitude() != null && s.getVenue().getLongitude() != null
                    ? Geo.round1(Geo.km(lat, lng, s.getVenue().getLatitude().doubleValue(), s.getVenue().getLongitude().doubleValue()))
                    : null;
            add("TICKETED", e.getId(), e.getTitle(), e.getCategory(), s.getStartTime(), s.getVenue().getName(), d,
                    e.getLanguage() != null && languages.containsKey(e.getLanguage()), attended, interests, now, scored, fallback);
        }

        // ---- community events
        for (CommunityEvent c : communityEventRepository.findByStatusAndStartTimeAfterOrderByStartTimeAsc(CommunityEventStatus.APPROVED, now)) {
            if (haveCommunityRsvp.contains(c.getId()) || c.getOrganizer().getId().equals(user.getId())) continue;
            Double d = hasLocation && c.getLatitude() != null && c.getLongitude() != null
                    ? Geo.round1(Geo.km(lat, lng, Geo.blur(c.getLatitude().doubleValue()), Geo.blur(c.getLongitude().doubleValue())))
                    : null;
            add("COMMUNITY", c.getId(), c.getTitle(), c.getCategory(), c.getStartTime(), c.getLocationName(), d,
                    false, attended, interests, now, scored, fallback);
        }

        scored.sort(Comparator.comparingDouble(Recommendation::score).reversed().thenComparing(Recommendation::startTime));
        fallback.sort(Comparator.comparing(Recommendation::startTime));
        List<Recommendation> out = new ArrayList<>(scored.subList(0, Math.min(LIMIT, scored.size())));
        for (Recommendation f : fallback) {                // new users: fill the list with what is coming up
            if (out.size() >= LIMIT) break;
            out.add(f);
        }
        return out;
    }

    private void add(String kind, Long id, String title, String category, LocalDateTime start, String venue, Double distance,
                     boolean sameLanguage, Map<String, Integer> attended, Set<String> interests, LocalDateTime now,
                     List<Recommendation> scored, List<Recommendation> fallback) {
        String cat = norm(category);
        double score = 0;
        List<String> reasons = new ArrayList<>();
        int n = attended.getOrDefault(cat, 0);
        if (n > 0) {
            score += 2.0 * Math.min(n, 5);
            reasons.add("You went to " + n + " " + pretty(cat) + (n > 1 ? " events" : " event"));
        }
        if (interests.contains(cat)) {
            score += 3;
            reasons.add("Matches your interests");
        }
        if (sameLanguage) score += 0.5;
        if (score > 0) {                                   // nearness and timing only break ties between relevant events
            if (Duration.between(now, start).toDays() < 7) {
                score += 1;
                reasons.add("Happening this week");
            }
            if (distance != null && distance <= 10) {
                score += 1;
                reasons.add(distance + " km away");
            } else if (distance != null && distance <= 25) {
                score += 0.5;
            }
        }
        String reason = reasons.isEmpty() ? "Coming up soon" : String.join(" · ", reasons.subList(0, Math.min(2, reasons.size())));
        Recommendation r = new Recommendation(kind, id, title, category, start, venue, distance, reason, Math.round(score * 10) / 10.0);
        (score > 0 ? scored : fallback).add(r);
    }

    private static String norm(String c) {
        String v = c == null ? "" : c.trim().toUpperCase(Locale.ROOT);
        return v.equals("STANDUP") || v.equals("STAND-UP") ? "COMEDY" : v;
    }

    private static String pretty(String cat) {
        return cat.isEmpty() ? "similar" : cat.toLowerCase(Locale.ROOT);
    }
}
