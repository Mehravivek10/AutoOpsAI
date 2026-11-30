package com.autoops.strategy;

import com.autoops.constants.DashboardType;
import com.autoops.constants.ResourceType;
import com.autoops.constants.WidgetType;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.monitoring.MonitoringService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class WebsiteDashboardStrategy implements DashboardGenerationStrategy {

    private final MonitoringService monitoringService;

    public WebsiteDashboardStrategy(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @Override
    public boolean supports(ResourceType resourceType) {
        return resourceType == ResourceType.WEBSITE;
    }

    @Override
    public ResourceAnalysis analyzeResource(ResourceEntity resource) {
        // Lightweight analysis placeholder
        return new ResourceAnalysis("Website analysis OK");
    }

    @Override
    public List<WidgetSpec> discoverWidgets(ResourceEntity resource, ResourceAnalysis analysis) {
        List<WidgetSpec> widgets = new ArrayList<>();
        int pos = 0;
        widgets.add(new WidgetSpec("Uptime", WidgetType.UPTIME, com.autoops.util.WidgetConfigBuilder.uptimeConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Latency", WidgetType.LATENCY, com.autoops.util.WidgetConfigBuilder.latencyConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Availability", WidgetType.AVAILABILITY, com.autoops.util.WidgetConfigBuilder.availabilityConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Status", WidgetType.STATUS_CARD, com.autoops.util.WidgetConfigBuilder.statusCardConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Activity Feed", WidgetType.ACTIVITY_FEED, com.autoops.util.WidgetConfigBuilder.activityFeedConfig(resource.getResourceUrl()), pos++));
        return widgets;
    }

    @Override
    public DashboardEntity generateDashboard(ResourceEntity resource, List<WidgetSpec> widgets) {
        DashboardEntity d = new DashboardEntity();
        d.setResourceId(resource.getId());
        d.setUserId(resource.getUserId());
        d.setDashboardName(resource.getResourceName() + " - Website Overview");
        d.setDashboardType(DashboardType.WEBSITE_MONITORING);
        d.setStatus(com.autoops.constants.DashboardStatus.CREATING);
        return d;
    }

    @Override
    public void initializeMonitoring(DashboardEntity dashboard) {
        monitoringService.startForResource(dashboard.getResourceId());
    }

    // configuration builders are provided by WidgetConfigBuilder in util package
}