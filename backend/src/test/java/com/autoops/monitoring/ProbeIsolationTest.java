package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class ProbeIsolationTest {
    @Test void checksEveryAddressAgainAfterAChange() throws Exception {
        var external=java.net.InetAddress.getByAddress(new byte[]{8,8,8,8});
        var internal=java.net.InetAddress.getLoopbackAddress();
        assertThat(OutboundTargets.checkedAddresses(new java.net.InetAddress[]{external})).containsExactly(external);
        assertThatThrownBy(()->OutboundTargets.checkedAddresses(new java.net.InetAddress[]{external,internal}))
                .isInstanceOf(java.net.UnknownHostException.class);
        assertThatThrownBy(()->OutboundTargets.checkedAddresses(new java.net.InetAddress[]{internal}))
                .isInstanceOf(java.net.UnknownHostException.class);
    }

    @Test void rejectsInternalTargetsAndNeverFollowsRedirects() throws Exception {
        var calls=new AtomicInteger();
        var fixture=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        fixture.createContext("/",exchange->{
            try (exchange) {
                calls.incrementAndGet();
                if (exchange.getRequestURI().getPath().equals("/large")) {
                    exchange.sendResponseHeaders(200,1048577);
                    exchange.getResponseBody().write(new byte[1048577]);
                } else {
                    exchange.getResponseHeaders().add("Location","http://fixture.autoops.test/other");
                    exchange.sendResponseHeaders(302,-1);
                }
            }
        });
        fixture.start();
        try (var probe=new HttpProbe("fixture.autoops.test","http://127.0.0.1:"+fixture.getAddress().getPort())) {
            for (var url:java.util.List.of("http://postgres/","http://[::ffff:127.0.0.1]/",
                    "http://fixture.autoops.test@127.0.0.1/","http://169.254.169.254/","http://fixture.autoops.test:5432/"))
                assertThatThrownBy(()->probe.validateTarget(url)).isInstanceOf(ValidationException.class);
            assertThat(calls.get()).isZero();
            assertThat(probe.probe("http://fixture.autoops.test/",true).statusCode()).isEqualTo(302);
            assertThat(calls.get()).isOne();
            assertThat(probe.probe("http://fixture.autoops.test/large",true).error()).isEqualTo("Response too large");
            assertThat(probe.probe("http://fixture.autoops.test/",true,"private").success()).isFalse();
            assertThat(calls.get()).isEqualTo(2);
        } finally { fixture.stop(0); }
    }
}
