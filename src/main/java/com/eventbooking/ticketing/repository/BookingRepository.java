package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.Booking;
import com.eventbooking.ticketing.enums.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserId(Long userId);

    List<Booking> findByShowIdAndStatus(Long showId, BookingStatus status);

    // Show and user are loaded in the same query, so nothing is lazy-loaded later
    @Query("SELECT b FROM Booking b JOIN FETCH b.show s JOIN FETCH b.user WHERE b.id = :id")
    Optional<Booking> findByIdWithShow(@Param("id") Long id);

    @Query("SELECT b FROM Booking b JOIN FETCH b.show s JOIN FETCH s.event " +
           "WHERE b.user.id = :userId ORDER BY b.createdAt DESC")
    List<Booking> findMyBookings(@Param("userId") Long userId);

    /**
     * The booking itself is the gate. "WHERE status = :from" means that of two simultaneous
     * requests (a double-click, two tabs) exactly ONE gets a row count of 1.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Booking b SET b.status = :to " +
           "WHERE b.id = :id AND b.user.id = :userId AND b.status = :from")
    int transition(@Param("id") Long id,
                   @Param("userId") Long userId,
                   @Param("from") BookingStatus from,
                   @Param("to") BookingStatus to);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Booking b SET b.status = :expired " +
           "WHERE b.status = :pending AND b.createdAt < :cutoff")
    int expirePending(@Param("pending") BookingStatus pending,
                      @Param("expired") BookingStatus expired,
                      @Param("cutoff") LocalDateTime cutoff);
}
