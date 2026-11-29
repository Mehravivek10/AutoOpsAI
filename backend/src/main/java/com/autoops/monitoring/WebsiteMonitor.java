package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Website monitor emits uptime, latency and availability metrics at configured intervals.
 */
public class WebsiteMonitor implements Monitor {

    @Override
    public Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds) {
        return Observable.interval(0, Math.max(1, intervalSeconds), TimeUnit.SECONDS)
                .observeOn(Schedulers.io())
                .flatMap(tick -> {
                    // In production, perform real HTTP checks. Here we simulate with random/deterministic data.
                    Map<String, Object> meta = new HashMap<>();
                    meta.put("url", resource.getResourceUrl());
                    Metric uptime = new Metric(resource.getId(), "UPTIME", 1.0, Instant.now(), meta);
                    Metric latency = new Metric(resource.getId(), "LATENCY", 120.0, Instant.now(), meta);
                    Metric availability = new Metric(resource.getId(), "AVAILABILITY", 99.9, Instant.now(), meta);
                    return Observable.fromArray(uptime, latency, availability);
                })
                .retry() // simple retry on error; production should use backoff
                ;
    }
}

