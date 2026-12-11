package com.ulo.lifecycle;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ulo.hr-events")
public class HrEventProperties {

    private String hmacSecret = "";
    private long replayWindowSeconds = 300L;
    private String businessZone = "UTC";
    private boolean exitDateSchedulerEnabled = true;

    public String getHmacSecret() {
        return hmacSecret;
    }

    public void setHmacSecret(String hmacSecret) {
        this.hmacSecret = hmacSecret;
    }

    public long getReplayWindowSeconds() {
        return replayWindowSeconds;
    }

    public void setReplayWindowSeconds(long replayWindowSeconds) {
        this.replayWindowSeconds = replayWindowSeconds;
    }

    public String getBusinessZone() {
        return businessZone;
    }

    public void setBusinessZone(String businessZone) {
        this.businessZone = businessZone;
    }

    public boolean isExitDateSchedulerEnabled() {
        return exitDateSchedulerEnabled;
    }

    public void setExitDateSchedulerEnabled(boolean exitDateSchedulerEnabled) {
        this.exitDateSchedulerEnabled = exitDateSchedulerEnabled;
    }
}
