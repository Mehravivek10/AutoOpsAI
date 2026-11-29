package com.autoops.constants;

public final class MonitoringConstants {
    private MonitoringConstants() {}

    // Default polling intervals in seconds (can be overridden via properties)
    public static final int DEFAULT_WEBSITE_INTERVAL = 60; // seconds
    public static final int DEFAULT_API_INTERVAL = 30; // seconds

    // property keys
    public static final String PROP_WEBSITE_INTERVAL = "monitoring.website.interval";
    public static final String PROP_API_INTERVAL = "monitoring.api.interval";
}

