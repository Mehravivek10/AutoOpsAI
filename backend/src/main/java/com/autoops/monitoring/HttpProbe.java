package com.autoops.monitoring;

import com.autoops.exception.ValidationException;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

public final class HttpProbe {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int MAX_RESPONSE_BYTES = 1_048_576;

    private HttpProbe() {}

    public static void validateTarget(String value) {
        try {
            URI uri = URI.create(value);
            if (uri.getScheme() == null || (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))) {
                throw new ValidationException("Resource URL must use http or https");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new ValidationException("Invalid resource URL");
            }
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                if (isUnsafeAddress(address)) {
                    throw new ValidationException("Private or local network targets are not allowed");
                }
            }
        } catch (ValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ValidationException("Invalid resource URL");
        }
    }

    private static boolean isUnsafeAddress(InetAddress address) {
        return address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isMulticastAddress();
    }

    public static ProbeResult probe(String value, boolean getRequest) {
        validateTarget(value);
        long started = System.nanoTime();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(value))
                    .timeout(TIMEOUT)
                    .header("Accept", "application/json, text/plain;q=0.9, */*;q=0.8")
                    .header("User-Agent", "AutoOpsAI-Monitor/1.0");
            HttpRequest request = getRequest ? builder.GET().build() : builder.method("HEAD", HttpRequest.BodyPublishers.noBody()).build();

            HttpResponse<InputStream> response = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(TIMEOUT)
                    .build()
                    .send(request, HttpResponse.BodyHandlers.ofInputStream());

            long elapsed = Duration.ofNanos(System.nanoTime() - started).toMillis();
            int status = response.statusCode();
            boolean success = status >= 200 && status < 400;
            String body = "";
            try (InputStream stream = response.body()) {
                if (getRequest && success) {
                    body = new String(stream.readNBytes(MAX_RESPONSE_BYTES), StandardCharsets.UTF_8);
                }
            }
            return new ProbeResult(status, elapsed, success, null, Instant.now(), body);
        } catch (Exception ex) {
            long elapsed = Duration.ofNanos(System.nanoTime() - started).toMillis();
            return new ProbeResult(0, elapsed, false, ex.getClass().getSimpleName(), Instant.now(), "");
        }
    }

    public record ProbeResult(int statusCode, long latencyMs, boolean success, String error, Instant timestamp, String responseBody) {}
}
