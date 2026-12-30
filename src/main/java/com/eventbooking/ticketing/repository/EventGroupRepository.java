package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.EventGroup;
import com.eventbooking.ticketing.enums.GroupStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EventGroupRepository extends JpaRepository<EventGroup, Long> {

    // Find all groups for a specific show with a given status (e.g., OPEN squads for a show)
    List<EventGroup> findByShowIdAndStatus(Long showId, GroupStatus status);

    // Find all groups created by a specific user
    List<EventGroup> findByCreatorId(Long creatorUserId);
}
