package com.eventbooking.ticketing.concurrency;

import com.eventbooking.ticketing.entity.CommunityEvent;
import com.eventbooking.ticketing.entity.User;
import com.eventbooking.ticketing.exceptions.ConflictException;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.service.RsvpService;
import com.eventbooking.ticketing.support.AbstractDbTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;

/** The database, not Java code, decides who gets a spot at a community event. */
class RsvpConcurrencyTest extends AbstractDbTest {

    @Autowired RsvpService rsvpService;

    /** 20 different people grab the last 5 spots at the same instant. */
    @Test
    void twentyThreadsFightForFiveSpots() throws Exception {
        User organizer = user("Organizer");
        CommunityEvent event = approvedEvent(organizer, 5);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String email = user("Guest").getEmail();
            tasks.add(() -> rsvpService.rsvp(email, event.getId()));
        }

        List<Throwable> results = race(tasks);

        assertThat(successes(results)).as("people who got a spot").isEqualTo(5);
        assertThat(failuresOf(results, ConflictException.class)).as("people told the event is full").isEqualTo(15);
        assertThat(count("SELECT rsvp_count FROM community_events WHERE id = ?", event.getId())).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM community_event_rsvps WHERE event_id = ? AND status = 'GOING'", event.getId())).isEqualTo(5);
    }

    /** One person double-clicking: the spot is counted once, and the counter matches the rows. */
    @Test
    void sameUserClickingTenTimesIsCountedOnce() throws Exception {
        CommunityEvent event = approvedEvent(user("Organizer"), 50);
        String email = user("Eager").getEmail();

        List<Throwable> results = race(repeat(10, () -> rsvpService.rsvp(email, event.getId())));

        assertThat(successes(results)).isEqualTo(1);
        assertThat(count("SELECT rsvp_count FROM community_events WHERE id = ?", event.getId())).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM community_event_rsvps WHERE event_id = ? AND status = 'GOING'", event.getId())).isEqualTo(1);
    }

    /** Cancelling is also a one-time gate: five clicks free exactly one spot. */
    @Test
    void cancellingFiveTimesFreesOneSpot() throws Exception {
        CommunityEvent event = approvedEvent(user("Organizer"), 10);
        String email = user("Guest").getEmail();
        rsvpService.rsvp(email, event.getId());
        assertThat(count("SELECT rsvp_count FROM community_events WHERE id = ?", event.getId())).isEqualTo(1);

        List<Throwable> results = race(repeat(5, () -> rsvpService.cancelRsvp(email, event.getId())));

        assertThat(successes(results)).isEqualTo(1);
        assertThat(failuresOf(results, ResourceNotFoundException.class)).isEqualTo(4);
        assertThat(count("SELECT rsvp_count FROM community_events WHERE id = ?", event.getId())).isZero();
    }
}
