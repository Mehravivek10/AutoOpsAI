package com.autoops.constants;

public final class WebSocketConstants {
    private WebSocketConstants() {}

    public static final String CONNECT_ENDPOINT = "/ws";
    public static final String APP_PREFIX = "/app";
    public static final String USER_DEST_PREFIX = "/user";

    public static final String TOPIC_PREFIX = "/topic"; // broker topics
    public static final String QUEUE_PREFIX = "/queue"; // broker queues

    // user-scoped destinations
    public static final String TOPIC_DASHBOARD_PROGRESS = "/queue/dashboard-progress";
    public static final String TOPIC_DASHBOARD_STATUS = "/queue/dashboard-status";
    public static final String TOPIC_RESOURCE_STATUS = "/queue/resource-status";
    public static final String TOPIC_MONITORING_EVENTS = "/queue/monitoring-events";
}

