package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Rsvp;
import com.eventbooking.ticketing.enums.RsvpStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RsvpRepository extends JpaRepository<Rsvp, Long> {

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    Optional<Rsvp> findByEventIdAndUserId(Long eventId, Long userId);

    // Used by the privacy mapper to decide whether exact coordinates may be shown
    boolean existsByEventIdAndUserEmailAndStatus(Long eventId, String email, RsvpStatus status);

    /** Conditional status change: of two simultaneous cancels only one gets a row count of 1. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Rsvp r SET r.status = :to WHERE r.event.id = :eventId AND r.user.id = :userId AND r.status = :from")
    int transition(@Param("eventId") Long eventId,
                   @Param("userId") Long userId,
                   @Param("from") RsvpStatus from,
                   @Param("to") RsvpStatus to);

    List<Rsvp> findByUserIdAndStatus(Long userId, RsvpStatus status);
}
