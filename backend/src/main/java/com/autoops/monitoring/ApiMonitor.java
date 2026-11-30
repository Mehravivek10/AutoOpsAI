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
                .flatMap(tick -> Observable.fromCallable(() -> HttpProbe.probe(resource.getResourceUrl(), true)))
                .flatMap(result -> {
                    Map<String, Object> meta = new HashMap<>();
                    meta.put("url", resource.getResourceUrl());
                    meta.put("statusCode", result.statusCode());
                    meta.put("timestamp", result.timestamp().toString());
                    if (result.error() != null) meta.put("error", result.error());

                    double availability = result.success() ? 100.0 : 0.0;
                    double errorRate = result.success() ? 0.0 : 100.0;
                    Metric respTime = new Metric(resource.getId(), "RESPONSE_TIME", (double) result.latencyMs(), result.timestamp(), meta);
                    Metric statusCode = new Metric(resource.getId(), "STATUS_CODE", (double) result.statusCode(), result.timestamp(), meta);
                    Metric availabilityMetric = new Metric(resource.getId(), "AVAILABILITY", availability, result.timestamp(), meta);
                    Metric errorRateMetric = new Metric(resource.getId(), "ERROR_RATE", errorRate, result.timestamp(), meta);
                    return Observable.fromArray(respTime, statusCode, availabilityMetric, errorRateMetric);
                })
                .retry(3);
    }
}