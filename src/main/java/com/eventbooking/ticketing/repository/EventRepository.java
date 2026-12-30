package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Event;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

    Page<Event> findByTitleContainingIgnoreCase(String title, Pageable pageable);

    /** Matches the event title, or the name or city of any venue that hosts one of its shows. */
    @Query("SELECT e FROM Event e WHERE LOWER(e.title) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "OR EXISTS (SELECT 1 FROM Show s WHERE s.event = e AND (" +
           "LOWER(s.venue.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(s.venue.city) LIKE LOWER(CONCAT('%', :q, '%'))))")
    Page<Event> searchByTitleOrVenue(@Param("q") String q, Pageable pageable);
}
