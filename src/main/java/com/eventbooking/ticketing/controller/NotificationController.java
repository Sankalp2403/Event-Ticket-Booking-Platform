package com.eventbooking.ticketing.controller;

import com.eventbooking.ticketing.dto.NotificationList;
import com.eventbooking.ticketing.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.Map;

/** The signed-in user's own notifications. */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public NotificationList mine(Principal principal) {
        return notificationService.mine(principal.getName());
    }

    @PostMapping("/{id}/read")
    public Map<String, String> read(Principal principal, @PathVariable("id") Long id) {
        notificationService.markRead(principal.getName(), id);
        return Map.of("message", "Marked as read");
    }

    @PostMapping("/read-all")
    public Map<String, String> readAll(Principal principal) {
        notificationService.markAllRead(principal.getName());
        return Map.of("message", "All marked as read");
    }
}
