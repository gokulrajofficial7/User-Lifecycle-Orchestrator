package com.ulo.lifecycle;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Spring-scheduled trigger for {@link ScheduledLifecycleRequestService}.
 * Active only when ulo.request-generator.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "ulo.request-generator.enabled", havingValue = "true")
public class ScheduledLifecycleRequestJob {

    private final ScheduledLifecycleRequestService service;

    public ScheduledLifecycleRequestJob(ScheduledLifecycleRequestService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${ulo.request-generator.poll-interval-ms:15000}")
    public void run() {
        service.tick(Instant.now());
    }
}
