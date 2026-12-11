package com.ulo.lifecycle;

import com.ulo.policies.PolicyTrigger;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Configuration properties for the controlled scheduled lifecycle request generator.
 */
@ConfigurationProperties(prefix = "ulo.request-generator")
public class RequestGeneratorProperties {

    private boolean enabled = false;
    private Duration interval = Duration.ofHours(1);
    private Duration randomDelay = Duration.ofMinutes(55);
    private int minPerWindow = 4;
    private int maxPerWindow = 5;
    private List<PolicyTrigger> allowedTriggers = List.of(
            PolicyTrigger.JOINER,
            PolicyTrigger.MOVER,
            PolicyTrigger.LEAVER
    );
    private String timeZone = "UTC";
    private long pollIntervalMs = 15000L;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Duration getInterval() {
        return interval;
    }

    public void setInterval(Duration interval) {
        this.interval = interval;
    }

    public Duration getRandomDelay() {
        return randomDelay;
    }

    public void setRandomDelay(Duration randomDelay) {
        this.randomDelay = randomDelay;
    }

    public int getMinPerWindow() {
        return minPerWindow;
    }

    public void setMinPerWindow(int minPerWindow) {
        this.minPerWindow = minPerWindow;
    }

    public int getMaxPerWindow() {
        return maxPerWindow;
    }

    public void setMaxPerWindow(int maxPerWindow) {
        this.maxPerWindow = maxPerWindow;
    }

    public List<PolicyTrigger> getAllowedTriggers() {
        return allowedTriggers;
    }

    public void setAllowedTriggers(List<PolicyTrigger> allowedTriggers) {
        this.allowedTriggers = allowedTriggers;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }

    public long getPollIntervalMs() {
        return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
        this.pollIntervalMs = pollIntervalMs;
    }
}
