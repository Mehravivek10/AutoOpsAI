package com.autoops.dto;

import com.autoops.constants.DashboardGenerationStage;

import java.time.Instant;
import java.util.UUID;

public class DashboardProgressEvent {
    private UUID dashboardId;
    private UUID resourceId;
    private DashboardGenerationStage currentStage;
    private int progressPercentage;
    private String message;
    private Instant timestamp;
    private String status;

    public DashboardProgressEvent() {}

    public DashboardProgressEvent(UUID dashboardId, UUID resourceId, DashboardGenerationStage currentStage, int progressPercentage, String message, Instant timestamp, String status) {
        this.dashboardId = dashboardId;
        this.resourceId = resourceId;
        this.currentStage = currentStage;
        this.progressPercentage = progressPercentage;
        this.message = message;
        this.timestamp = timestamp;
        this.status = status;
    }

    public UUID getDashboardId() { return dashboardId; }
    public void setDashboardId(UUID dashboardId) { this.dashboardId = dashboardId; }
    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID resourceId) { this.resourceId = resourceId; }
    public DashboardGenerationStage getCurrentStage() { return currentStage; }
    public void setCurrentStage(DashboardGenerationStage currentStage) { this.currentStage = currentStage; }
    public int getProgressPercentage() { return progressPercentage; }
    public void setProgressPercentage(int progressPercentage) { this.progressPercentage = progressPercentage; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}

