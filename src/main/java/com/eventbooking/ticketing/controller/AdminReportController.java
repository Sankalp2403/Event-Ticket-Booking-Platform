package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.OccupancyReport;
import com.eventbooking.ticketing.service.OccupancyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminReportController {

    private final OccupancyService occupancyService;

    /** Seat occupancy and revenue per show, plus totals. */
    @GetMapping("/occupancy")
    public OccupancyReport occupancy() {
        return occupancyService.report();
    }
}
