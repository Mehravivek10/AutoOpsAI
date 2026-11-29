package com.autoops.monitoring;

import com.autoops.test.TestFixtures;
import io.reactivex.rxjava3.core.Observable;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.verify;

public class MetricCollectorTest {

    @Test
    public void subscribe_persistsAndPublishes() {
        var persistence = Mockito.mock(MetricPersistenceService.class);
        var publisher = Mockito.mock(MonitoringEventPublisher.class);

        UUID rid = UUID.randomUUID();
    var collector = new MetricCollector(rid, "owner", persistence, publisher);

        var metric = new Metric(rid, "LATENCY", 123.4, Instant.now(), Map.of("url", "https://x"));
        Observable<Metric> source = Observable.just(metric);
        collector.subscribe(source);

        // allow subscription to run
        try { Thread.sleep(50); } catch (InterruptedException ignored) {}

        verify(persistence).persistMetric(metric);
        verify(publisher).publishMetricUpdate("owner", rid, null, "LATENCY", 123.4);
        collector.stop();
    }
}

