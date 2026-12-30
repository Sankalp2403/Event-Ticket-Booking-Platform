package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.ReportRequest;
import com.eventbooking.ticketing.dto.ReportResponse;
import com.eventbooking.ticketing.enums.ReportStatus;
import com.eventbooking.ticketing.service.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** Any signed-in user can report. */
    @PostMapping("/api/v1/reports")
    public ResponseEntity<ReportResponse> create(Principal principal, @Valid @RequestBody ReportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.create(principal.getName(), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/reports")
    public List<ReportResponse> list(@RequestParam(required = false) ReportStatus status) {
        return reportService.list(status);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/reports/{id}/resolve")
    public ReportResponse resolve(@PathVariable("id") Long id, @RequestBody(required = false) Map<String, String> body) {
        return reportService.resolve(id, body == null ? null : body.get("note"));
    }
}
