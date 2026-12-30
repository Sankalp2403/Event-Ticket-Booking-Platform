package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Show;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShowRepository extends JpaRepository<Show, Long> {

    List<Show> findByEventId(Long eventId);

    /** Upcoming shows at venues inside a bounding box (venues without coordinates never match). */
    @Query("SELECT s FROM Show s JOIN FETCH s.venue v JOIN FETCH s.event " +
           "WHERE v.latitude BETWEEN :minLat AND :maxLat AND v.longitude BETWEEN :minLng AND :maxLng " +
           "AND s.startTime > :now AND s.status <> :cancelled ORDER BY s.startTime")
    List<Show> findUpcomingInBox(@Param("minLat") java.math.BigDecimal minLat, @Param("maxLat") java.math.BigDecimal maxLat,
                                 @Param("minLng") java.math.BigDecimal minLng, @Param("maxLng") java.math.BigDecimal maxLng,
                                 @Param("now") java.time.LocalDateTime now,
                                 @Param("cancelled") com.eventbooking.ticketing.enums.ShowStatus cancelled);

    @Query("SELECT s FROM Show s JOIN FETCH s.event JOIN FETCH s.venue ORDER BY s.startTime DESC")
    List<Show> findAllWithEventAndVenue();

    /** All upcoming, not cancelled shows with venue and event loaded (used by recommendations). */
    @Query("SELECT s FROM Show s JOIN FETCH s.venue JOIN FETCH s.event " +
           "WHERE s.startTime > :now AND s.status <> :cancelled ORDER BY s.startTime")
    List<Show> findAllUpcoming(@Param("now") java.time.LocalDateTime now,
                               @Param("cancelled") com.eventbooking.ticketing.enums.ShowStatus cancelled);

    /** Upcoming, not cancelled shows for a page of events, with the venue loaded in the same query. */
    @Query("SELECT s FROM Show s JOIN FETCH s.venue JOIN FETCH s.event " +
           "WHERE s.event.id IN :eventIds AND s.startTime > :now AND s.status <> :cancelled ORDER BY s.startTime")
    List<Show> findUpcomingByEventIds(@Param("eventIds") java.util.Collection<Long> eventIds,
                                      @Param("now") java.time.LocalDateTime now,
                                      @Param("cancelled") com.eventbooking.ticketing.enums.ShowStatus cancelled);

    // venue and event are loaded in the same query, so mapping to a DTO never lazy-loads
    @Query("SELECT s FROM Show s JOIN FETCH s.venue JOIN FETCH s.event " +
           "WHERE s.event.id = :eventId ORDER BY s.startTime")
    List<Show> findByEventIdWithVenue(@Param("eventId") Long eventId);
}
