package com.autoops.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DashboardGenerationTracker {

    public enum Stage {
        RESOURCE_ANALYSIS,
        WIDGET_DISCOVERY,
        WIDGET_GENERATION,
        DASHBOARD_CREATION,
        MONITORING_SETUP,
        COMPLETED,
        FAILED
    }

    private final Map<UUID, Stage> progress = new ConcurrentHashMap<>();
    private final Map<UUID, String> messages = new ConcurrentHashMap<>();

    public void setStage(UUID dashboardId, Stage stage, String message) {
        progress.put(dashboardId, stage);
        messages.put(dashboardId, message);
    }

    public Stage getStage(UUID dashboardId) { return progress.get(dashboardId); }

    public String getMessage(UUID dashboardId) { return messages.get(dashboardId); }

    public void remove(UUID dashboardId) { progress.remove(dashboardId); messages.remove(dashboardId); }
}

