package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class ApiMonitor implements Monitor {

    @Override
    public Observable<Metric> monitor(ResourceEntity resource, int intervalSeconds) {
        return Observable.interval(0, Math.max(1, intervalSeconds), TimeUnit.SECONDS)
                .observeOn(Schedulers.io())
                .flatMap(tick -> {
                    Map<String, Object> meta = new HashMap<>();
                    meta.put("url", resource.getResourceUrl());
                    Metric respTime = new Metric(resource.getId(), "RESPONSE_TIME", 200.0, Instant.now(), meta);
                    Metric statusCode = new Metric(resource.getId(), "STATUS_CODE", 200.0, Instant.now(), meta);
                    Metric availability = new Metric(resource.getId(), "AVAILABILITY", 99.5, Instant.now(), meta);
                    Metric errorRate = new Metric(resource.getId(), "ERROR_RATE", 0.5, Instant.now(), meta);
                    return Observable.fromArray(respTime, statusCode, availability, errorRate);
                })
                .retry();
    }
}

