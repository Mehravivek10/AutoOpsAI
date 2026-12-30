package com.autoops.events;

import com.autoops.dto.DashboardProgressEvent;

import java.util.UUID;

public final class DashboardEvents {
    private DashboardEvents() {}

    public record ResourceCreated(UUID resourceId, Long userId) {}

    public record MonitoringChanged(Long userId, UUID restartResourceId) {}

    public record ProgressReady(String username, DashboardProgressEvent progress) {}

    public static class DashboardGenerationStarted {
        public final UUID dashboardId;
        public final UUID resourceId;
        public DashboardGenerationStarted(UUID dashboardId, UUID resourceId) { this.dashboardId = dashboardId; this.resourceId = resourceId; }
    }

    public static class WidgetGenerated {
        public final UUID widgetId;
        public final UUID dashboardId;
        public final String widgetName;
        public WidgetGenerated(UUID widgetId, UUID dashboardId, String widgetName) { this.widgetId = widgetId; this.dashboardId = dashboardId; this.widgetName = widgetName; }
    }

    public static class DashboardCreated {
        public final UUID dashboardId;
        public DashboardCreated(UUID dashboardId) { this.dashboardId = dashboardId; }
    }

    public static class MonitoringInitialized {
        public final UUID dashboardId;
        public MonitoringInitialized(UUID dashboardId) { this.dashboardId = dashboardId; }
    }

    public static class DashboardGenerationCompleted {
        public final UUID dashboardId;
        public DashboardGenerationCompleted(UUID dashboardId) { this.dashboardId = dashboardId; }
    }

    public static class DashboardGenerationFailed {
        public final UUID dashboardId;
        public final String reason;
        public DashboardGenerationFailed(UUID dashboardId, String reason) { this.dashboardId = dashboardId; this.reason = reason; }
    }
}

