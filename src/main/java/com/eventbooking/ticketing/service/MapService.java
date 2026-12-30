package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.MapPin;
import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.entity.Show;
import com.eventbooking.ticketing.entity.Venue;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.ShowStatus;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.ShowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Events around a point: ticketed shows (by venue) and community events, within a radius, nearest first. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MapService {

    static final double MAX_RADIUS_KM = 200;

    private final ShowRepository showRepository;
    private final CommunityEventRepository communityEventRepository;
    private final Clock clock;

    public List<MapPin> pins(double lat, double lng, double radiusKm, String category, boolean includeCommunity) {
        double r = Math.min(Math.max(radiusKm, 0.5), MAX_RADIUS_KM);
        double dLat = r / 111.0;
        double dLng = r / (111.0 * Math.max(0.01, Math.cos(Math.toRadians(lat))));
        BigDecimal minLat = bd(lat - dLat), maxLat = bd(lat + dLat), minLng = bd(lng - dLng), maxLng = bd(lng + dLng);
        LocalDateTime now = LocalDateTime.now(clock);
        String cat = category == null || category.isBlank() ? null : category.trim();

        // one pin per event + venue, showing the earliest upcoming show (the query is ordered by start time)
        Map<String, MapPin> ticketed = new LinkedHashMap<>();
        for (Show s : showRepository.findUpcomingInBox(minLat, maxLat, minLng, maxLng, now, ShowStatus.CANCELLED)) {
            Venue v = s.getVenue();
            Event e = s.getEvent();
            if (cat != null && !cat.equalsIgnoreCase(e.getCategory())) continue;
            double d = Geo.km(lat, lng, v.getLatitude().doubleValue(), v.getLongitude().doubleValue());
            if (d > r) continue;
            ticketed.putIfAbsent(e.getId() + ":" + v.getId(), new MapPin("TICKETED", e.getId(), e.getTitle(),
                    e.getCategory(), v.getName(), v.getCity(), v.getLatitude().doubleValue(), v.getLongitude().doubleValue(),
                    Geo.round1(d), s.getStartTime(), false));
        }
        List<MapPin> out = new ArrayList<>(ticketed.values());

        if (includeCommunity) {
            for (CommunityEvent c : communityEventRepository.findEventsInBoundingBox(
                    CommunityEventStatus.APPROVED, minLat, maxLat, minLng, maxLng)) {
                if (!c.getStartTime().isAfter(now)) continue;
                if (cat != null && (c.getCategory() == null || !cat.equalsIgnoreCase(c.getCategory()))) continue;
                double blurLat = Geo.blur(c.getLatitude().doubleValue()), blurLng = Geo.blur(c.getLongitude().doubleValue());
                double d = Geo.km(lat, lng, blurLat, blurLng);   // from the blurred spot, so distances do not leak the exact one
                if (d > r) continue;
                out.add(new MapPin("COMMUNITY", c.getId(), c.getTitle(), c.getCategory(), c.getLocationName(), null,
                        blurLat, blurLng, Geo.round1(d), c.getStartTime(), true));
            }
        }
        out.sort(Comparator.comparingDouble(MapPin::distanceKm));
        return out;
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }
}
