package com.autoops.service;

import com.autoops.entity.ResourceEntity;
import com.autoops.strategy.DashboardGenerationStrategy;
import com.autoops.strategy.StrategyRegistry;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ResourceAnalyzerService {

    private final StrategyRegistry registry;

    public ResourceAnalyzerService(StrategyRegistry registry) {
        this.registry = registry;
    }

    public DashboardGenerationInput analyze(ResourceEntity resource) {
        DashboardGenerationStrategy strategy = registry.findFor(resource.getResourceType());
        DashboardGenerationStrategy.ResourceAnalysis analysis = strategy.analyzeResource(resource);
        List<DashboardGenerationStrategy.WidgetSpec> widgets = strategy.discoverWidgets(resource, analysis);
        return new DashboardGenerationInput(strategy, analysis, widgets);
    }

    public record DashboardGenerationInput(DashboardGenerationStrategy strategy, DashboardGenerationStrategy.ResourceAnalysis analysis, List<DashboardGenerationStrategy.WidgetSpec> widgets) {}
}

