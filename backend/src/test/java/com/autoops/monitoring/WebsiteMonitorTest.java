package com.autoops.monitoring;

import com.autoops.test.TestFixtures;
import io.reactivex.rxjava3.observers.TestObserver;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

public class WebsiteMonitorTest {

    @Test
    public void monitor_emitsMetrics() {
        var r = TestFixtures.sampleWebsiteResource(null, 1L);
        WebsiteMonitor m = new WebsiteMonitor();
        // use small interval
        TestObserver<Metric> to = m.monitor(r, 1).test();
        // wait for a couple emissions
        to.awaitCount(3);
        to.assertValueCount(3);
        to.dispose();
    }
}

