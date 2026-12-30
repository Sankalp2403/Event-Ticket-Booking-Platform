package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.Recommendation;
import com.eventbooking.ticketing.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** Needs a login: recommendations are built from the user's own past events. lat and lng are optional. */
@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping
    public List<Recommendation> mine(Principal principal,
                                     @RequestParam(required = false) Double lat,
                                     @RequestParam(required = false) Double lng) {
        return recommendationService.forUser(principal.getName(), lat, lng);
    }
}
