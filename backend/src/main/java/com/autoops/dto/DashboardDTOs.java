package com.autoops.dto;

import com.autoops.constants.DashboardStatus;
import com.autoops.constants.DashboardType;
import com.autoops.constants.WidgetType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DashboardDTOs {

    public static class DashboardResponse {
        private UUID id;
        private UUID resourceId;
        private Long userId;
        private String dashboardName;
        private DashboardType dashboardType;
        private DashboardStatus status;
        private Instant createdAt;
        private Instant updatedAt;

        // getters/setters
        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public UUID getResourceId() { return resourceId; }
        public void setResourceId(UUID resourceId) { this.resourceId = resourceId; }
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public String getDashboardName() { return dashboardName; }
        public void setDashboardName(String dashboardName) { this.dashboardName = dashboardName; }
        public DashboardType getDashboardType() { return dashboardType; }
        public void setDashboardType(DashboardType dashboardType) { this.dashboardType = dashboardType; }
        public DashboardStatus getStatus() { return status; }
        public void setStatus(DashboardStatus status) { this.status = status; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
        public Instant getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class DashboardSummaryResponse {
        private UUID id;
        private String dashboardName;
        private DashboardType dashboardType;
        private DashboardStatus status;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getDashboardName() { return dashboardName; }
        public void setDashboardName(String dashboardName) { this.dashboardName = dashboardName; }
        public DashboardType getDashboardType() { return dashboardType; }
        public void setDashboardType(DashboardType dashboardType) { this.dashboardType = dashboardType; }
        public DashboardStatus getStatus() { return status; }
        public void setStatus(DashboardStatus status) { this.status = status; }
    }

    public static class WidgetResponse {
        private UUID id;
        private UUID dashboardId;
        private String widgetName;
        private WidgetType widgetType;
        private Integer widgetPosition;
        private String widgetConfigurationJson;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public UUID getDashboardId() { return dashboardId; }
        public void setDashboardId(UUID dashboardId) { this.dashboardId = dashboardId; }
        public String getWidgetName() { return widgetName; }
        public void setWidgetName(String widgetName) { this.widgetName = widgetName; }
        public WidgetType getWidgetType() { return widgetType; }
        public void setWidgetType(WidgetType widgetType) { this.widgetType = widgetType; }
        public Integer getWidgetPosition() { return widgetPosition; }
        public void setWidgetPosition(Integer widgetPosition) { this.widgetPosition = widgetPosition; }
        public String getWidgetConfigurationJson() { return widgetConfigurationJson; }
        public void setWidgetConfigurationJson(String widgetConfigurationJson) { this.widgetConfigurationJson = widgetConfigurationJson; }
    }

    public static class DashboardCreationResponse {
        private UUID dashboardId;
        private String message;

        public DashboardCreationResponse() {}
        public DashboardCreationResponse(UUID dashboardId, String message) { this.dashboardId = dashboardId; this.message = message; }
        public UUID getDashboardId() { return dashboardId; }
        public void setDashboardId(UUID dashboardId) { this.dashboardId = dashboardId; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    public static class DashboardGenerationProgressResponse {
        private String stage;
        private String message;

        public String getStage() { return stage; }
        public void setStage(String stage) { this.stage = stage; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }
}

