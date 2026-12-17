package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MonitoringLimits {
    private final int maxResources;
    private final int maxActive;
    private final int minInterval;

    public MonitoringLimits(@Value("${app.monitor.max-resources}") int maxResources,
                            @Value("${app.monitor.max-active}") int maxActive,
                            @Value("${app.monitor.min-interval-seconds}") int minInterval) {
        if (maxActive < 1 || maxResources < maxActive || minInterval < 10) {
            throw new IllegalArgumentException("Monitoring limits require 1 <= active <= total and an interval of at least 10 seconds");
        }
        this.maxResources = maxResources;
        this.maxActive = maxActive;
        this.minInterval = minInterval;
    }

    public View view() {
        return new View(maxResources, maxActive, minInterval);
    }

    public record View(int maxResources, int maxActive, int minIntervalSeconds) {}

    public int maxResources() {
        return maxResources;
    }

    public int maxActive() {
        return maxActive;
    }

    public int interval(Integer requested) {
        return Math.max(minInterval, requested == null ? 60 : requested);
    }

    public void validateInterval(Integer requested) {
        if (requested != null && requested < minInterval) {
            throw new ValidationException("Monitoring interval must be at least " + minInterval + " seconds");
        }
    }
}
