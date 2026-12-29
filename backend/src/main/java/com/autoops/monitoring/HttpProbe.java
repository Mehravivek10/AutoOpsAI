package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Scheduler;
import io.reactivex.rxjava3.schedulers.Schedulers;
import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpHead;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Component
public class HttpProbe implements AutoCloseable {
    private static final Timeout TIMEOUT = Timeout.ofSeconds(5);
    private static final int MAX_RESPONSE_BYTES = 1_048_576;

    private final OutboundTargets targets;
    private final CloseableHttpClient client;
    private final ScheduledThreadPoolExecutor deadline;
    private final ExecutorService workers;
    private final Scheduler scheduler;

    public HttpProbe(@Value("${app.monitor.allowed-hosts}") String allowedHosts,
                     @Value("${app.monitor.egress-proxy}") String proxyUrl) {
        HttpHost proxy = proxyUrl.isBlank() ? null : parseProxy(proxyUrl);
        targets = new OutboundTargets(allowedHosts, proxy == null);
        var manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new DnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        // Only the operator-configured proxy may use an internal address.
                        if (proxy != null && proxy.getHostName().equalsIgnoreCase(host)) {
                            return InetAddress.getAllByName(host);
                        }
                        return OutboundTargets.resolvePublic(host);
                    }

                    @Override
                    public String resolveCanonicalHostname(String host) {
                        return host;
                    }
                })
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(TIMEOUT).setSocketTimeout(TIMEOUT).build())
                .setMaxConnPerRoute(8).setMaxConnTotal(32).build();
        client = HttpClients.custom().setConnectionManager(manager).setProxy(proxy)
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(TIMEOUT).setResponseTimeout(TIMEOUT).build())
                .build();
        deadline = new ScheduledThreadPoolExecutor(1,
                Thread.ofPlatform().daemon().name("monitor-deadline-", 0).factory());
        deadline.setRemoveOnCancelPolicy(true);
        workers = Executors.newFixedThreadPool(32,
                Thread.ofPlatform().daemon().name("monitor-probe-", 0).factory());
        scheduler = Schedulers.from(workers, true);
    }

    private static HttpHost parseProxy(String value) {
        URI uri = URI.create(value);
        if (!"http".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getPort() < 1 || uri.getPort() > 65535 || uri.getRawUserInfo() != null
                || !uri.getRawPath().isEmpty() || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Monitoring proxy must be an HTTP origin with an explicit port");
        }
        return new HttpHost(uri.getScheme(), uri.getHost(), uri.getPort());
    }

    Observable<ProbeResult> poll(String target, boolean getRequest, int intervalSeconds) {
        return Observable.timer(Math.max(1, intervalSeconds), TimeUnit.SECONDS)
                .flatMap(tick -> Observable.fromCallable(() -> probe(target, getRequest)).subscribeOn(scheduler))
                .repeat();
    }

    public void validateTarget(String value) {
        targets.validate(value);
    }

    public ProbeResult probe(String value, boolean getRequest) {
        return probe(value, getRequest, null);
    }

    ProbeResult probe(String value, boolean getRequest, String token) {
        long started = System.nanoTime();
        try {
            var target = targets.validate(value);
            HttpUriRequestBase request = getRequest ? new HttpGet(target) : new HttpHead(target);
            if (token != null) {
                if (!"https".equalsIgnoreCase(target.getScheme())) throw new ValidationException("HTTPS required");
                request.setHeader("Authorization", "Bearer " + token);
            }
            request.setHeader("Accept", "application/json, text/plain;q=0.9, */*;q=0.8");
            request.setHeader("User-Agent", "AutoOpsAI-Monitor/1.0");
            var timeout = deadline.schedule(request::cancel, TIMEOUT.toMilliseconds(), TimeUnit.MILLISECONDS);
            try (var response = client.executeOpen(null, request, null)) {
                try {
                    int status = response.getCode();
                    if (response.containsHeader("X-Squid-Error") || status == 407) {
                        return new ProbeResult(0, elapsed(started), false, "Proxy error", Instant.now(), "");
                    }
                    boolean success = status >= 200 && status < 400;
                    String body = "";
                    // Credentialed probes only collect HTTP status and timing. Never ingest a reflected token.
                    if (token == null && getRequest && success && response.getEntity() != null) {
                        byte[] bytes = response.getEntity().getContent().readNBytes(MAX_RESPONSE_BYTES + 1);
                        if (bytes.length > MAX_RESPONSE_BYTES) {
                            return new ProbeResult(status, elapsed(started), false, "Response too large", Instant.now(), "");
                        }
                        body = new String(bytes, StandardCharsets.UTF_8);
                    }
                    return new ProbeResult(status, elapsed(started), success, null, Instant.now(), body);
                } finally {
                    // Abort any unread body before close tries to drain it.
                    request.cancel();
                }
            } finally {
                timeout.cancel(false);
            }
        } catch (ValidationException ex) {
            return new ProbeResult(0, elapsed(started), false, ex.getMessage(), Instant.now(), "");
        } catch (IOException ex) {
            return new ProbeResult(0, elapsed(started), false, ex.getClass().getSimpleName(), Instant.now(), "");
        }
    }

    private static long elapsed(long started) {
        return Duration.ofNanos(System.nanoTime() - started).toMillis();
    }

    @Override
    @PreDestroy
    public void close() throws IOException {
        deadline.shutdownNow();
        workers.shutdownNow();
        client.close();
    }

    public record ProbeResult(int statusCode, long latencyMs, boolean success, String error, Instant timestamp, String responseBody) {}
}
