package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.dto.NotificationList;
import com.eventbooking.ticketing.dto.NotificationResponse;
import com.eventbooking.ticketing.entity.Notification;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.NotificationType;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.NotificationRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * In-app notifications (the bell). send() runs inside the caller's transaction, so a notification exists only if
 * the thing it talks about really happened.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @Transactional
    public void send(Long userId, NotificationType type, String message, String link) {
        if (userId == null) return;
        String text = message == null ? "" : message.length() > 250 ? message.substring(0, 249) + "…" : message;
        notificationRepository.save(Notification.builder()
                .user(userRepository.getReferenceById(userId))
                .type(type)
                .message(text)
                .link(link)
                .build());
        log.info("NOTIFICATION [{}] for user {}: {}", type, userId, text);
    }

    @Transactional(readOnly = true)
    public NotificationList mine(String email) {
        User user = loadUser(email);
        List<NotificationResponse> items = notificationRepository.findTop30ByUserIdOrderByCreatedAtDesc(user.getId())
                .stream().map(NotificationService::toResponse).toList();
        return new NotificationList(items, notificationRepository.countByUserIdAndReadFalse(user.getId()));
    }

    @Transactional
    public void markRead(String email, Long id) {
        User user = loadUser(email);
        Notification n = notificationRepository.findById(id)
                .filter(x -> x.getUser().getId().equals(user.getId()))   // someone else's notification looks like "not found"
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        n.setRead(true);
    }

    @Transactional
    public void markAllRead(String email) {
        User user = loadUser(email);
        notificationRepository.findByUserIdAndReadFalse(user.getId()).forEach(n -> n.setRead(true));
    }

    private User loadUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private static NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getMessage(), n.getLink(), n.isRead(), n.getCreatedAt());
    }
}
