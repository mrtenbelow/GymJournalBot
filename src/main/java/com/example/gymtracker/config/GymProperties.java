package com.example.gymtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration for the Gym tracker application.
 */
@Component
@ConfigurationProperties(prefix = "gym")
public class GymProperties {

    /**
     * The timezone used for "today" date resolution.
     * Defaults to UTC if not configured.
     */
    private String timeZone = "UTC";

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }
}
