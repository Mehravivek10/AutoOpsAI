package com.autoops.monitoring;

import com.autoops.test.TestFixtures;
import io.reactivex.rxjava3.observers.TestObserver;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

public class WebsiteMonitorTest {

    @Test
    public void monitor_emitsMetrics() throws Exception {
        var r = TestFixtures.sampleWebsiteResource(null, 1L);
        try (var probe = new HttpProbe("", "")) {
            WebsiteMonitor monitor = new WebsiteMonitor(probe);
            TestObserver<Metric> observer = monitor.monitor(r, 1).take(3).test();
            observer.awaitDone(10, TimeUnit.SECONDS).assertValueCount(3).assertComplete();
        }
    }
}

