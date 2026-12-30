package com.eventbooking.ticketing.support;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.Squad;
import com.eventbooking.ticketing.entity.SquadMember;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.enums.CommunityEventStatus;
import com.eventbooking.ticketing.enums.SquadMemberStatus;
import com.eventbooking.ticketing.repository.CommunityEventRepository;
import com.eventbooking.ticketing.repository.SquadMemberRepository;
import com.eventbooking.ticketing.repository.SquadRepository;
import com.eventbooking.ticketing.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base class for tests that need the real MySQL test database (event_booking_test).
 * Must NOT be @Transactional: every service call has to commit in its own transaction on its own thread,
 * exactly like real requests, otherwise the race the tests are about never happens.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractDbTest {

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UserRepository userRepository;
    @Autowired protected CommunityEventRepository eventRepository;
    @Autowired protected SquadRepository squadRepository;
    @Autowired protected SquadMemberRepository squadMemberRepository;

    @Value("${spring.datasource.url}")
    String datasourceUrl;

    private final AtomicInteger counter = new AtomicInteger();

    @BeforeEach
    void cleanTestDatabase() {
        // SAFETY: these DELETEs must never run against the development database.
        assertThat(datasourceUrl).as("These tests delete all rows. They may only run on event_booking_test.")
                .contains("event_booking_test");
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

    // ------------------------------------------------------------ data helpers

    protected User user(String name) {
        String email = name.toLowerCase() + counter.incrementAndGet() + "@test.local";
        return userRepository.save(User.builder().name(name).email(email).passwordHash("not-used-in-these-tests").build());
    }

    /** An APPROVED event five days from now. capacity null = unlimited. */
    protected CommunityEvent approvedEvent(User organizer, Integer capacity) {
        return eventRepository.save(CommunityEvent.builder()
                .organizer(organizer).title("Test event " + counter.incrementAndGet()).category("CONCERT")
                .latitude(new BigDecimal("18.5204000")).longitude(new BigDecimal("73.8567000")).locationName("Test venue")
                .startTime(LocalDateTime.now().plusDays(5)).maxCapacity(capacity).status(CommunityEventStatus.APPROVED).build());
    }

    protected Squad squad(User host, CommunityEvent event, int maxMembers) {
        return squadRepository.save(Squad.builder().name("Squad " + counter.incrementAndGet()).event(event).host(host)
                .maxMembers(maxMembers).currentMemberCount(1).createdAt(LocalDateTime.now()).build());
    }

    protected void membership(Squad squad, User user, SquadMemberStatus status) {
        squadMemberRepository.save(SquadMember.builder().squad(squad).user(user).status(status).build());
    }

    protected long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    // ------------------------------------------------------------ race harness

    /** Starts every task on its own thread at the same instant. Returns each task's exception, or null if it succeeded. */
    protected List<Throwable> race(List<Callable<Object>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Throwable>> futures = new ArrayList<>();
        for (Callable<Object> task : tasks) {
            futures.add(pool.submit((Callable<Throwable>) () -> {
                ready.countDown();
                go.await();
                try {
                    task.call();
                    return null;
                } catch (Throwable e) {
                    return e;
                }
            }));
        }
        ready.await();
        go.countDown();
        List<Throwable> results = new ArrayList<>();
        for (Future<Throwable> f : futures) results.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return results;
    }

    /** The same task n times (for "one person clicks n times"). */
    protected static List<Callable<Object>> repeat(int n, Callable<Object> task) {
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < n; i++) tasks.add(task);
        return tasks;
    }

    protected static long successes(List<Throwable> results) {
        return results.stream().filter(r -> r == null).count();
    }

    protected static long failuresOf(List<Throwable> results, Class<? extends Throwable> type) {
        return results.stream().filter(type::isInstance).count();
    }
}
