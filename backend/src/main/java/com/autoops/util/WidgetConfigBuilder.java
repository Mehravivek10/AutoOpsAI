package com.autoops.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Small builder utilities to create widget configuration maps.
 * These return plain maps that are later serialized to JSON by WidgetGeneratorService.
 */
public final class WidgetConfigBuilder {
    private WidgetConfigBuilder() {}

    public static Map<String,Object> uptimeConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","uptime");
        m.put("target", url);
        m.put("intervalSeconds", 60);
        return m;
    }

    public static Map<String,Object> latencyConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","latency");
        m.put("target", url);
        m.put("method","GET");
        return m;
    }

    public static Map<String,Object> availabilityConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","availability");
        m.put("target", url);
        return m;
    }

    public static Map<String,Object> statusCardConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","status_card");
        m.put("target", url);
        return m;
    }

    public static Map<String,Object> activityFeedConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","activity_feed");
        m.put("target", url);
        return m;
    }

    public static Map<String,Object> requestCountConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","request_count");
        m.put("target", url);
        return m;
    }

    public static Map<String,Object> errorRateConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","error_rate");
        m.put("target", url);
        return m;
    }

    public static Map<String,Object> responseTimeConfig(String url) {
        Map<String,Object> m = new HashMap<>();
        m.put("type","response_time");
        m.put("target", url);
        return m;
    }
}

