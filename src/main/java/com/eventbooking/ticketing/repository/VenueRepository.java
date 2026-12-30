package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueRepository extends JpaRepository<Venue, Long> {
}
