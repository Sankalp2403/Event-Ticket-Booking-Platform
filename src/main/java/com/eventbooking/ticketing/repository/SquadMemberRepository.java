package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.SquadMember;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SquadMemberRepository extends JpaRepository<SquadMember, Long> {

    Optional<SquadMember> findBySquadIdAndUserId(Long squadId, Long userId);

    // Added methods for service queries
    List<SquadMember> findByUserId(Long userId);
    List<SquadMember> findBySquadId(Long squadId);

    void deleteBySquadIdAndUserEmail(Long squadId, String email);

    boolean existsBySquadIdAndUserIdAndStatus(Long squadId, Long userId, SquadMemberStatus status);

    /** Removes the membership row only if it is in the given state (the gate for "leave": one click frees one seat). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SquadMember m WHERE m.squad.id = :squadId AND m.user.id = :userId AND m.status = :status")
    int deleteWithStatus(@Param("squadId") Long squadId, @Param("userId") Long userId, @Param("status") SquadMemberStatus status);

    /** Conditional status change */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE SquadMember m SET m.status = :to " +
            "WHERE m.squad.id = :squadId AND m.user.id = :userId AND m.status = :from")
    int transition(@Param("squadId") Long squadId,
                   @Param("userId") Long userId,
                   @Param("from") SquadMemberStatus from,
                   @Param("to") SquadMemberStatus to);
}
