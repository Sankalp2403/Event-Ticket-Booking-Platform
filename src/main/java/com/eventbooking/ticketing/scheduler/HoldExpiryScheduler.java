package com.eventbooking.ticketing.scheduler;

import com.eventbooking.ticketing.service.HoldExpiryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HoldExpiryScheduler {

    private final HoldExpiryService holdExpiryService;

    @Scheduled(fixedRate = 60_000)
    public void run() {
        try {
            holdExpiryService.releaseExpired();
        } catch (Exception e) {
            // never let one failed run stop the schedule
            log.error("Hold expiry job failed", e);
        }
    }
}
