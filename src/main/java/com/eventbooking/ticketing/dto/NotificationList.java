package com.eventbooking.ticketing.dto;

import java.util.List;

/** The bell: the latest notifications and how many are still unread. */
public record NotificationList(List<NotificationResponse> items, long unread) { }
