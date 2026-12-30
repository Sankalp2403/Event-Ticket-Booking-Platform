package com.eventbooking.ticketing.service;

import com.eventbooking.ticketing.exceptions.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window rate limiter kept in memory: "at most N actions per key in the last W seconds".
 * Good for one server. With several servers the counters would have to move to a shared store (for example Redis).
 * Switch it off with app.rate-limit.enabled=false (the tests do this where they hammer one action).
 */
@Component
public class RateLimiter {

    private final boolean enabled;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public RateLimiter(@Value("${app.rate-limit.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    /** Records one action, or throws TooManyRequestsException (HTTP 429) when the limit is already used up. */
    public void check(String key, int max, int windowSeconds, String message) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        long cutoff = now - windowSeconds * 1000L;
        boolean allowed;
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst() < cutoff) q.pollFirst();
            allowed = q.size() < max;
            if (allowed) q.addLast(now);
        }
        if (hits.size() > 10_000) sweep(cutoff);   // keep memory bounded
        if (!allowed) throw new TooManyRequestsException(message);
    }

    private void sweep(long cutoff) {
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                Deque<Long> q = e.getValue();
                while (!q.isEmpty() && q.peekFirst() < cutoff) q.pollFirst();
                return q.isEmpty();
            }
        });
    }
}
