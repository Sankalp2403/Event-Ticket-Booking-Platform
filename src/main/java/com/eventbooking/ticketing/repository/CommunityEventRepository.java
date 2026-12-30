package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.EventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface CommunityEventRepository extends JpaRepository<CommunityEvent, Long> {

    List<CommunityEvent> findByStatus(CommunityEventStatus status);

    // Bounding-box query using the latitude/longitude index for map/location views
    @Query("SELECT ce FROM CommunityEvent ce WHERE ce.status = :status AND ce.latitude BETWEEN :minLat AND :maxLat AND ce.longitude BETWEEN :minLng AND :maxLng")
    List<CommunityEvent> findEventsInBoundingBox(
            @Param("status") CommunityEventStatus status,
            @Param("minLat") BigDecimal minLat,
            @Param("maxLat") BigDecimal maxLat,
            @Param("minLng") BigDecimal minLng,
            @Param("maxLng") BigDecimal maxLng);

    /**
     * The atomic capacity gate. A NULL max_capacity means "no limit".
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE CommunityEvent c SET c.rsvpCount = c.rsvpCount + 1 " +
            "WHERE c.id = :eventId AND (c.maxCapacity IS NULL OR c.rsvpCount < c.maxCapacity)")
    int incrementRsvpCountIfSpaceAvailable(@Param("eventId") Long eventId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE CommunityEvent c SET c.rsvpCount = c.rsvpCount - 1 WHERE c.id = :eventId AND c.rsvpCount > 0")
    int decrementRsvpCount(@Param("eventId") Long eventId);

    List<CommunityEvent> findByEventType(EventType eventType);

    // Fixed return type to List<CommunityEvent> so service can map it cleanly
    List<CommunityEvent> findByStatusOrderByStartTimeAsc(CommunityEventStatus status);

    List<CommunityEvent> findByStatusAndStartTimeAfterOrderByStartTimeAsc(CommunityEventStatus status, LocalDateTime now);

}
