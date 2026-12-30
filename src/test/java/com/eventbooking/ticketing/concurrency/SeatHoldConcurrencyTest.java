package com.eventbooking.ticketing.concurrency;

import com.eventbooking.ticketing.dto.*;
import com.eventbooking.ticketing.entity.ShowSeat;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.repository.ShowSeatRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import com.eventbooking.ticketing.service.AdminService;
import com.eventbooking.ticketing.service.BookingService;
import com.eventbooking.ticketing.service.HoldExpiryService;
import com.eventbooking.ticketing.service.HoldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves that the database, not Java code, decides who gets a seat.
 *
 * IMPORTANT: this class must NOT be @Transactional. Every service call has to run (and commit)
 * in its own transaction on its own thread, exactly like real requests do.
 */
@SpringBootTest
@ActiveProfiles("test")
class SeatHoldConcurrencyTest {

    @Autowired HoldService holdService;
    @Autowired BookingService bookingService;
    @Autowired HoldExpiryService holdExpiryService;
    @Autowired AdminService adminService;
    @Autowired UserRepository userRepository;
    @Autowired ShowSeatRepository showSeatRepository;
    @Autowired JdbcTemplate jdbc;

    @Value("${spring.datasource.url}")
    String datasourceUrl;

    // ------------------------------------------------------------------ setup

    @BeforeEach
    void cleanTestDatabase() {
        // SAFETY: the DELETEs below must never run against the development database.
        assertThat(datasourceUrl)
                .as("These tests delete all rows. They may only run on event_booking_test.")
                .contains("event_booking_test");

        // children first, so no foreign key is ever violated; a table that does not exist is skipped
        for (String table : List.of("squad_messages", "squad_members", "squads", "community_event_rsvps",
                "payments", "show_seats", "bookings", "group_messages", "group_members", "event_groups",
                "event_rsvps", "community_events", "notifications", "reports", "user_blocks",
                "shows", "seats", "venues", "events", "users")) {
            try {
                jdbc.execute("DELETE FROM " + table);
            } catch (DataAccessException ignored) {
                // table not present in this database
            }
        }
    }

    private record Fixture(Long showId, List<Long> showSeatIds) {}

    private Fixture createShowWithSeats(int seatCount) {
        VenueResponse venue = adminService.createVenue(
                new CreateVenueRequest("Test Hall", "Pune", "1 Test Rd", null, null, 1, seatCount));
        EventResponse event = adminService.createEvent(
                new CreateEventRequest("Concurrency Show", "test", "CONCERT", "en", 60));
        ShowResponse show = adminService.createShow(new CreateShowRequest(
                event.id(), venue.id(), LocalDateTime.now().plusDays(10), new BigDecimal("500.00")));
        List<Long> ids = showSeatRepository.findSeatMap(show.id()).stream().map(ShowSeat::getId).toList();
        assertThat(ids).hasSize(seatCount);
        return new Fixture(show.id(), ids);
    }

    private List<User> createUsers(int count) {
        List<User> users = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            users.add(userRepository.save(User.builder()
                    .name("User " + i)
                    .email("user" + i + "@test.local")
                    .passwordHash("not-a-real-hash")
                    .build()));
        }
        return users;
    }

    private HoldRequest holdRequest(Long showId, List<Long> seatIds) {
        HoldRequest r = new HoldRequest();
        r.setShowId(showId);
        r.setSeatIds(seatIds);
        return r;
    }

    // ---------------------------------------------------------- race harness

    private interface Task { void run() throws Exception; }

    private record Outcome(int successes, int conflicts, List<Throwable> unexpected) {}

    /** Starts every task on its own thread, holds them at a gate, then releases them together. */
    private Outcome race(List<Task> tasks) throws Exception {
        int n = tasks.size();
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Throwable> unexpected = Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> futures = new ArrayList<>();

        for (Task task : tasks) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    task.run();
                    successes.incrementAndGet();
                } catch (ConflictException e) {
                    conflicts.incrementAndGet();          // the expected "you lost" answer (HTTP 409)
                } catch (Throwable t) {
                    unexpected.add(t);                    // anything else is a real problem
                }
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        go.countDown();                                   // all threads start at once
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        return new Outcome(successes.get(), conflicts.get(), unexpected);
    }

    private String seatStatus(Long showSeatId) {
        return jdbc.queryForObject("SELECT status FROM show_seats WHERE id = ?", String.class, showSeatId);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ------------------------------------------------------------------ tests

    @Test
    void tenUsersRaceForTheSameSeat_exactlyOneWins() throws Exception {
        Fixture f = createShowWithSeats(6);
        List<User> users = createUsers(10);
        Long contestedSeat = f.showSeatIds().get(0);

        List<Task> tasks = new ArrayList<>();
        for (User u : users) {
            tasks.add(() -> holdService.holdSeats(u.getEmail(), holdRequest(f.showId(), List.of(contestedSeat))));
        }
        Outcome outcome = race(tasks);

        assertThat(outcome.unexpected()).as("unexpected errors (deadlock? lock timeout?)").isEmpty();
        assertThat(outcome.successes()).as("winners").isEqualTo(1);
        assertThat(outcome.conflicts()).as("losers (HTTP 409)").isEqualTo(9);

        assertThat(seatStatus(contestedSeat)).isEqualTo("HELD");
        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE id = ? AND booking_id IS NOT NULL", contestedSeat))
                .as("the held seat points at the winner's booking").isEqualTo(1);
        // the nine losers' bookings were rolled back, none were kept
        assertThat(count("SELECT COUNT(*) FROM bookings WHERE status = 'PENDING'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE show_id = ? AND status = 'AVAILABLE'", f.showId()))
                .isEqualTo(5);
    }

    @RepeatedTest(5)
    void overlappingMultiSeatHolds_neverBothSucceed_andNothingIsHalfHeld() throws Exception {
        Fixture f = createShowWithSeats(6);
        List<User> users = createUsers(2);
        List<Long> ids = f.showSeatIds();

        // A wants seats 0 and 1, B wants seats 1 and 2. They collide on seat 1.
        List<Task> tasks = List.of(
                () -> holdService.holdSeats(users.get(0).getEmail(), holdRequest(f.showId(), List.of(ids.get(0), ids.get(1)))),
                () -> holdService.holdSeats(users.get(1).getEmail(), holdRequest(f.showId(), List.of(ids.get(1), ids.get(2)))));
        Outcome outcome = race(tasks);

        assertThat(outcome.unexpected()).as("unexpected errors (deadlock?)").isEmpty();
        assertThat(outcome.successes()).isEqualTo(1);
        assertThat(outcome.conflicts()).isEqualTo(1);
        // all-or-nothing: only the winner's 2 seats are held, the loser left nothing behind
        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE show_id = ? AND status = 'HELD'", f.showId()))
                .isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM bookings WHERE status = 'PENDING'")).isEqualTo(1);
    }

    @Test
    void sixUsersTakingDifferentSeats_allSucceed() throws Exception {
        // guards against a lock that is too strict: different seats must NOT block each other
        Fixture f = createShowWithSeats(6);
        List<User> users = createUsers(6);

        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            User u = users.get(i);
            Long seat = f.showSeatIds().get(i);
            tasks.add(() -> holdService.holdSeats(u.getEmail(), holdRequest(f.showId(), List.of(seat))));
        }
        Outcome outcome = race(tasks);

        assertThat(outcome.unexpected()).isEmpty();
        assertThat(outcome.successes()).isEqualTo(6);
        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE show_id = ? AND status = 'HELD'", f.showId()))
                .isEqualTo(6);
    }

    @Test
    void doubleClickOnConfirm_paysExactlyOnce() throws Exception {
        Fixture f = createShowWithSeats(6);
        User user = createUsers(1).get(0);
        HoldResponse hold = holdService.holdSeats(user.getEmail(),
                holdRequest(f.showId(), List.of(f.showSeatIds().get(0))));

        // the same user confirms the same booking from 5 threads at once
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> bookingService.confirm(user.getEmail(), hold.getBookingId()));
        }
        Outcome outcome = race(tasks);

        assertThat(outcome.unexpected()).isEmpty();
        assertThat(outcome.successes()).as("exactly one confirm wins").isEqualTo(1);
        assertThat(outcome.conflicts()).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM payments")).as("one payment, not five").isEqualTo(1);
        assertThat(seatStatus(f.showSeatIds().get(0))).isEqualTo("BOOKED");
    }

    @Test
    void expiredHold_canBeTakenOverImmediately() throws Exception {
        Fixture f = createShowWithSeats(6);
        List<User> users = createUsers(2);
        Long seat = f.showSeatIds().get(0);

        holdService.holdSeats(users.get(0).getEmail(), holdRequest(f.showId(), List.of(seat)));
        jdbc.update("UPDATE show_seats SET held_until = '2020-01-01 00:00:00' WHERE id = ?", seat);

        // no expiry job has run, but the second user can still take the seat
        holdService.holdSeats(users.get(1).getEmail(), holdRequest(f.showId(), List.of(seat)));

        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE id = ? AND held_by = ?", seat, users.get(1).getId()))
                .isEqualTo(1);
    }

    @Test
    void expiryJob_releasesSeatsAndExpiresTheBooking() {
        Fixture f = createShowWithSeats(6);
        User user = createUsers(1).get(0);
        Long seat = f.showSeatIds().get(0);

        HoldResponse hold = holdService.holdSeats(user.getEmail(), holdRequest(f.showId(), List.of(seat)));
        jdbc.update("UPDATE show_seats SET held_until = '2020-01-01 00:00:00' WHERE id = ?", seat);
        jdbc.update("UPDATE bookings SET created_at = '2020-01-01 00:00:00' WHERE id = ?", hold.getBookingId());

        holdExpiryService.releaseExpired();

        assertThat(seatStatus(seat)).isEqualTo("AVAILABLE");
        assertThat(count("SELECT COUNT(*) FROM show_seats WHERE id = ? AND held_by IS NULL AND booking_id IS NULL", seat))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, hold.getBookingId()))
                .isEqualTo("EXPIRED");
    }
}
