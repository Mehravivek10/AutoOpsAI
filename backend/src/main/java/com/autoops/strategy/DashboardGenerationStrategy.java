package com.autoops.strategy;

import com.autoops.dto.DashboardDTOs;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.ResourceEntity;

import java.util.List;

/**
 * Strategy interface for resource-specific dashboard generation.
 */
public interface DashboardGenerationStrategy {
    boolean supports(com.autoops.constants.ResourceType resourceType);

    ResourceAnalysis analyzeResource(ResourceEntity resource);

    List<WidgetSpec> discoverWidgets(ResourceEntity resource, ResourceAnalysis analysis);

    DashboardEntity generateDashboard(ResourceEntity resource, List<WidgetSpec> widgets);

    void initializeMonitoring(DashboardEntity dashboard);

    record ResourceAnalysis(String summary) {}
    record WidgetSpec(String name, com.autoops.constants.WidgetType widgetType, java.util.Map<String, Object> config, int position) {}
}

