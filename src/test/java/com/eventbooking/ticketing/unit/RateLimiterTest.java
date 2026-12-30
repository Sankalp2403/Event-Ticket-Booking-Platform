package com.eventbooking.ticketing.unit;

import com.eventbooking.ticketing.exceptions.TooManyRequestsException;
import com.eventbooking.ticketing.service.RateLimiter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Plain unit test: no Spring, no database. */
class RateLimiterTest {

    @Test
    void allowsUpToTheLimitThenBlocks() {
        RateLimiter limiter = new RateLimiter(true);
        for (int i = 0; i < 3; i++) limiter.check("k", 3, 60, "slow down");
        assertThatThrownBy(() -> limiter.check("k", 3, 60, "slow down"))
                .isInstanceOf(TooManyRequestsException.class).hasMessage("slow down");
    }

    @Test
    void eachKeyHasItsOwnBudget() {
        RateLimiter limiter = new RateLimiter(true);
        limiter.check("alice", 1, 60, "x");
        assertThatCode(() -> limiter.check("bob", 1, 60, "x")).doesNotThrowAnyException();
    }

    @Test
    void windowSlidesOnceOldHitsExpire() throws Exception {
        RateLimiter limiter = new RateLimiter(true);
        limiter.check("k", 1, 1, "x");
        Thread.sleep(1200);
        assertThatCode(() -> limiter.check("k", 1, 1, "x")).doesNotThrowAnyException();
    }

    @Test
    void canBeSwitchedOff() {
        RateLimiter limiter = new RateLimiter(false);
        for (int i = 0; i < 100; i++) limiter.check("k", 1, 60, "x");
    }
}
