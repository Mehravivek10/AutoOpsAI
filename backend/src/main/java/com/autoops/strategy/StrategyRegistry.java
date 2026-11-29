package com.autoops.strategy;

import com.autoops.constants.ResourceType;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StrategyRegistry {

    private final List<DashboardGenerationStrategy> strategies;

    public StrategyRegistry(List<DashboardGenerationStrategy> strategies) {
        this.strategies = strategies;
    }

    public DashboardGenerationStrategy findFor(ResourceType type) {
        return strategies.stream()
                .filter(s -> s.supports(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No strategy for type=" + type));
    }
}

