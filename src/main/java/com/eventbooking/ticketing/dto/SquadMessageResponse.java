package com.eventbooking.ticketing.dto;

import com.eventbooking.ticketing.entity.SquadMessage;

import java.time.LocalDateTime;

/** What the chat returns: the sender's display name only. Never the User entity (it holds the password hash). */
public record SquadMessageResponse(Long id, String sender, String message, LocalDateTime sentAt) {
    public static SquadMessageResponse of(SquadMessage m) {
        return new SquadMessageResponse(m.getId(), m.getSender().getName(), m.getMessage(), m.getSentAt());
    }
}
