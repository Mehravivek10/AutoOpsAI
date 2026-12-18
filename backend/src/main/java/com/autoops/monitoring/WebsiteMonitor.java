package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import io.reactivex.rxjava3.core.Observable;

import java.util.HashMap;
import java.util.Map;

/**
 * Website monitor emits uptime, latency and availability metrics at configured intervals.
 */
public class WebsiteMonitor implements Monitor {

    private final HttpProbe probe;

    public WebsiteMonitor(HttpProbe probe) {
        this.probe = probe;
    }

    @Override
    public Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds) {
        return probe.poll(resource.getResourceUrl(), false, intervalSeconds)
                .flatMap(result -> {
                    Map<String, Object> meta = new HashMap<>();
                    meta.put("url", resource.getResourceUrl());
                    meta.put("statusCode", result.statusCode());
                    meta.put("timestamp", result.timestamp().toString());
                    if (result.error() != null) meta.put("error", result.error());

                    double up = result.success() ? 1.0 : 0.0;
                    double availability = result.success() ? 100.0 : 0.0;
                    Metric uptime = new Metric(resource.getId(), "UPTIME", up, result.timestamp(), meta);
                    Metric latency = new Metric(resource.getId(), "LATENCY", (double) result.latencyMs(), result.timestamp(), meta);
                    Metric availabilityMetric = new Metric(resource.getId(), "AVAILABILITY", availability, result.timestamp(), meta);
                    return Observable.fromArray(uptime, latency, availabilityMetric);
                })
                .retry(3);
    }
}