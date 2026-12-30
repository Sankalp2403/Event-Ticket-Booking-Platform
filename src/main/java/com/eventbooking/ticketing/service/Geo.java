package com.eventbooking.ticketing.service;

/** Small distance helpers for the map and recommendations. */
final class Geo {
    private Geo() { }

    /** Great-circle distance in kilometres (haversine). */
    static double km(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0088;
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Rounds to 2 decimals (about 1 km): used so a community event's exact spot is not published. */
    static double blur(double degrees) {
        return Math.round(degrees * 100.0) / 100.0;
    }

    static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
