package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.ShowSeat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface ShowSeatRepository extends JpaRepository<ShowSeat, Long> {

    @Query("SELECT ss FROM ShowSeat ss JOIN FETCH ss.seat s " +
           "WHERE ss.show.id = :showId ORDER BY s.rowLabel, s.seatNo")
    List<ShowSeat> findSeatMap(@Param("showId") Long showId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowSeat ss WHERE ss.show.id = :showId AND ss.id IN :ids ORDER BY ss.id")
    List<ShowSeat> findAllByIdsWithPessimisticLock(@Param("showId") Long showId, @Param("ids") List<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "INSERT INTO show_seats (show_id, seat_id, price, status, version) " +
                   "SELECT :showId, s.id, :price, 'AVAILABLE', 0 " +
                   "FROM seats s WHERE s.venue_id = :venueId", nativeQuery = true)
    void initializeShowSeatsForShow(@Param("showId") Long showId,
                                    @Param("venueId") Long venueId,
                                    @Param("price") BigDecimal price);

    // ---------------- HOLD ----------------
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE show_seats " +
                   "SET status = 'HELD', held_by = :userId, held_until = :expiresAt, version = version + 1 " +
                   "WHERE show_id = :showId AND id IN (:showSeatIds) " +
                   "AND (status = 'AVAILABLE' OR (status = 'HELD' AND held_until < :now))",
           nativeQuery = true)
    int holdSeats(@Param("showId") Long showId,
                  @Param("showSeatIds") List<Long> showSeatIds,
                  @Param("userId") Long userId,
                  @Param("expiresAt") LocalDateTime expiresAt,
                  @Param("now") LocalDateTime now);

    @Query("SELECT ss FROM ShowSeat ss WHERE ss.show.id = :showId AND ss.id IN :ids ORDER BY ss.id")
    List<ShowSeat> findByShowAndIds(@Param("showId") Long showId, @Param("ids") List<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE show_seats SET booking_id = :bookingId " +
                   "WHERE show_id = :showId AND id IN (:showSeatIds) AND held_by = :userId",
           nativeQuery = true)
    int linkSeatsToBooking(@Param("bookingId") Long bookingId,
                           @Param("showId") Long showId,
                           @Param("showSeatIds") List<Long> showSeatIds,
                           @Param("userId") Long userId);

    // ---------------- CONFIRM / CANCEL / EXPIRY ----------------
    List<ShowSeat> findByBookingIdOrderById(Long bookingId);

    long countByBookingId(Long bookingId);

    // Only seats this user still holds AND whose hold has not run out become BOOKED
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE show_seats SET status = 'BOOKED', held_until = NULL, version = version + 1 " +
                   "WHERE booking_id = :bookingId AND held_by = :userId " +
                   "AND status = 'HELD' AND held_until >= :now", nativeQuery = true)
    int markBooked(@Param("bookingId") Long bookingId,
                   @Param("userId") Long userId,
                   @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE show_seats SET status = 'AVAILABLE', held_by = NULL, held_until = NULL, " +
                   "booking_id = NULL, version = version + 1 WHERE booking_id = :bookingId",
           nativeQuery = true)
    int releaseSeatsOfBooking(@Param("bookingId") Long bookingId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE show_seats SET status = 'AVAILABLE', held_by = NULL, held_until = NULL, " +
                   "booking_id = NULL, version = version + 1 " +
                   "WHERE status = 'HELD' AND held_until < :now", nativeQuery = true)
    int releaseExpiredHolds(@Param("now") LocalDateTime now);

    List<ShowSeat> findByShowIdAndSeatIdIn(Long showId, List<Long> seatIds);

    /** Rows of [showId, status, seat count, sum of prices] for the occupancy report. */
    @Query("SELECT ss.show.id, ss.status, COUNT(ss), SUM(ss.price) FROM ShowSeat ss GROUP BY ss.show.id, ss.status")
    List<Object[]> countByShowAndStatus();
}
