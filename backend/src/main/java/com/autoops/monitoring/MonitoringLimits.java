package com.autoops.monitoring;

import com.autoops.billing.BillingPlan;
import com.autoops.exception.ValidationException;
import com.autoops.repository.BillingAccountRepository;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MonitoringLimits {
    private final int maxResources;
    private final int maxActive;
    private final int minInterval;
    private final BillingAccountRepository billing;

    @Autowired
    public MonitoringLimits(@Value("${app.monitor.max-resources}") int maxResources,
                            @Value("${app.monitor.max-active}") int maxActive,
                            @Value("${app.monitor.min-interval-seconds}") int minInterval, BillingAccountRepository billing) {
        if (maxActive < 1 || maxResources < maxActive || maxResources > Integer.MAX_VALUE / 4 || minInterval < 10) {
            throw new IllegalArgumentException("Monitoring limits require 1 <= active <= total and an interval of at least 10 seconds");
        }
        this.maxResources = maxResources;
        this.maxActive = maxActive;
        this.minInterval = minInterval;
        this.billing = billing;
    }

    public View forPlan(BillingPlan plan) {
        return new View(Math.multiplyExact(maxResources, plan.multiplier()), Math.multiplyExact(maxActive, plan.multiplier()), minInterval);
    }

    public View forUser(Long userId) {
        return forPlan(billing.findById(userId).map(account -> account.activePlan(Instant.now())).orElse(BillingPlan.STARTER));
    }

    public record View(int maxResources, int maxActive, int minIntervalSeconds) {}

    public int interval(Integer requested) {
        return Math.max(minInterval, requested == null ? 60 : requested);
    }

    public void validateInterval(Integer requested) {
        if (requested != null && requested < minInterval) {
            throw new ValidationException("Monitoring interval must be at least " + minInterval + " seconds");
        }
    }
}
