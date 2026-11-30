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
public class ApiDashboardStrategy implements DashboardGenerationStrategy {

    private final MonitoringService monitoringService;

    public ApiDashboardStrategy(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @Override
    public boolean supports(ResourceType resourceType) {
        return resourceType == ResourceType.API;
    }

    @Override
    public ResourceAnalysis analyzeResource(ResourceEntity resource) {
        return new ResourceAnalysis("API analysis OK");
    }

    @Override
    public List<WidgetSpec> discoverWidgets(ResourceEntity resource, ResourceAnalysis analysis) {
        List<WidgetSpec> widgets = new ArrayList<>();
        int pos = 0;
        widgets.add(new WidgetSpec("Request Count", WidgetType.REQUEST_COUNT, com.autoops.util.WidgetConfigBuilder.requestCountConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Error Rate", WidgetType.ERROR_RATE, com.autoops.util.WidgetConfigBuilder.errorRateConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Response Time", WidgetType.RESPONSE_TIME, com.autoops.util.WidgetConfigBuilder.responseTimeConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Status", WidgetType.STATUS_CARD, com.autoops.util.WidgetConfigBuilder.statusCardConfig(resource.getResourceUrl()), pos++));
        widgets.add(new WidgetSpec("Activity Feed", WidgetType.ACTIVITY_FEED, com.autoops.util.WidgetConfigBuilder.activityFeedConfig(resource.getResourceUrl()), pos++));
        return widgets;
    }

    @Override
    public DashboardEntity generateDashboard(ResourceEntity resource, List<WidgetSpec> widgets) {
        DashboardEntity d = new DashboardEntity();
        d.setResourceId(resource.getId());
        d.setUserId(resource.getUserId());
        d.setDashboardName(resource.getResourceName() + " - API Overview");
        d.setDashboardType(DashboardType.API_MONITORING);
        d.setStatus(com.autoops.constants.DashboardStatus.CREATING);
        return d;
    }

    @Override
    public void initializeMonitoring(DashboardEntity dashboard) {
        monitoringService.startForResource(dashboard.getResourceId());
    }

    private String widgetConfig(WidgetType type) {
        return String.format("{\"type\":\"%s\"}", type.name());
    }
}