package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Squad;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SquadRepository extends JpaRepository<Squad, Long> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Squad s SET s.currentMemberCount = s.currentMemberCount + 1 " +
            "WHERE s.id = :squadId AND s.currentMemberCount < s.maxMembers")
    int incrementMemberCountIfSpaceAvailable(@Param("squadId") Long squadId);

    /** Frees one place; the host always stays, so the count never goes below 1. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Squad s SET s.currentMemberCount = s.currentMemberCount - 1 " +
            "WHERE s.id = :squadId AND s.currentMemberCount > 1")
    int decrementMemberCount(@Param("squadId") Long squadId);

    // Add this exact method to resolve the runtime exception
    List<Squad> findByEventStartTimeAfterOrderByCreatedAtDesc(LocalDateTime now);

    List<Squad> findByHostId(Long hostId);
}
