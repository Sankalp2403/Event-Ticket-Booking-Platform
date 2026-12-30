package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.SquadMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface SquadMessageRepository extends JpaRepository<SquadMessage, Long> {
    
    // Used for the chat polling mechanism to fetch new messages chronologically
    List<SquadMessage> findBySquadIdAndSentAtAfterOrderBySentAtAsc(Long squadId, LocalDateTime sentAt);
}