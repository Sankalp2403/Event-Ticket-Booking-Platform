package com.eventbooking.ticketing.enums;

public enum VibeTag {
    JUST_FOR_FUN("Just for fun"),
    LANGUAGE_PRACTICE("Language practice"),
    NETWORKING("Networking"),
    CONCERT_BUDDIES("Concert buddies");

    private final String displayName;

    VibeTag(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
