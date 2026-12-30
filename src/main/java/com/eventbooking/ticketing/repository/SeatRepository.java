package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Seat;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    // "venue" is the property, "Id" is its id: resolves to venue.id
    long countByVenueId(Long venueId);
}
