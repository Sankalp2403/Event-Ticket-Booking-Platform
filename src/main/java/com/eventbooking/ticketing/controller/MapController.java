package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.MapPin;
import com.eventbooking.ticketing.service.MapService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Open to guests (see SecurityConfig): events near a point, for the map page. */
@RestController
@RequestMapping("/api/v1/public/map")
@RequiredArgsConstructor
public class MapController {

    private final MapService mapService;

    @GetMapping("/events")
    public List<MapPin> events(@RequestParam double lat,
                               @RequestParam double lng,
                               @RequestParam(defaultValue = "10") double radiusKm,
                               @RequestParam(required = false) String category,
                               @RequestParam(defaultValue = "true") boolean community) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new com.eventbooking.ticketing.exceptions.BadRequestException("Latitude or longitude is out of range.");
        }
        return mapService.pins(lat, lng, radiusKm, category, community);
    }
}
