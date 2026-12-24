package com.autoops.billing;

import com.autoops.exception.ValidationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Price;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.SubscriptionListParams;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

@Component
public class StripePayments {
    private static final Logger log = LoggerFactory.getLogger(StripePayments.class);
    private static final Set<String> EVENTS = Set.of("checkout.session.completed", "checkout.session.async_payment_succeeded",
            "customer.subscription.created", "customer.subscription.updated", "customer.subscription.deleted",
            "customer.subscription.paused", "customer.subscription.resumed");

    private final StripeClient client;
    private final String signingSecret;
    private final boolean live;
    private final URI origin;
    private final ObjectMapper json;

    public StripePayments(@Value("${app.billing.stripe-key}") String key,
                          @Value("${app.billing.webhook-secret}") String signingSecret,
                          @Value("${app.billing.origin}") String origin,
                          @Value("${app.billing.proxy}") String proxy,
                          ObjectMapper json) {
        this.signingSecret = signingSecret;
        this.json = json;
        live = key.startsWith("sk_live_") || key.startsWith("rk_live_");
        this.origin = URI.create(origin);
        if (key.isBlank() || signingSecret.isBlank()) {
            this.client = null;
            return;
        }
        if (!live && !key.startsWith("sk_test_") && !key.startsWith("rk_test_")) {
            throw new IllegalArgumentException("Configure a Stripe test or live secret key");
        }
        validateOrigin(this.origin, live);
        var builder = StripeClient.builder().setApiKey(key).setConnectTimeout(3500).setReadTimeout(7000).setMaxNetworkRetries(1);
        if (!proxy.isBlank()) {
            var target = URI.create(proxy);
            if (!"http".equals(target.getScheme()) || target.getHost() == null || target.getPort() < 1) {
                throw new IllegalArgumentException("Billing proxy must be an HTTP origin with an explicit port");
            }
            builder.setConnectionProxy(new Proxy(Proxy.Type.HTTP,
                    InetSocketAddress.createUnresolved(target.getHost(), target.getPort())));
        }
        this.client = builder.build();
    }

    public boolean enabled() { return client != null; }
    public boolean testMode() { return enabled() && !live; }

    public Price price(String id) {
        return call(() -> client.v1().prices().retrieve(id));
    }

    public String createCustomer(long accountId, String key) {
        return call(() -> client.v1().customers().create(
                CustomerCreateParams.builder().putMetadata("autoops_user_id", Long.toString(accountId)).build(),
                options(key))).getId();
    }

    public List<Subscription> subscriptions(String customer) {
        var response = call(() -> client.v1().subscriptions().list(SubscriptionListParams.builder()
                .setCustomer(customer).setStatus(SubscriptionListParams.Status.ALL).setLimit(100L).build()));
        if (Boolean.TRUE.equals(response.getHasMore())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Too many subscriptions for automatic billing reconciliation");
        }
        return response.getData();
    }

    public Session checkout(String customer, long userId, String price, String key) {
        var params = SessionCreateParams.builder().setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setCustomer(customer).setClientReferenceId(Long.toString(userId))
                .setSuccessUrl(origin + "/billing?checkout=complete")
                .setCancelUrl(origin + "/billing?checkout=canceled")
                .addLineItem(SessionCreateParams.LineItem.builder().setPrice(price).setQuantity(1L).build()).build();
        return call(() -> client.v1().checkout().sessions().create(params, options(key)));
    }

    public Session session(String id) {
        return call(() -> client.v1().checkout().sessions().retrieve(id));
    }

    public void expire(String id) {
        call(() -> client.v1().checkout().sessions().expire(id));
    }

    public String portal(String customer) {
        var params = com.stripe.param.billingportal.SessionCreateParams.builder().setCustomer(customer)
                .setReturnUrl(origin + "/billing").build();
        return redirect(call(() -> client.v1().billingPortal().sessions().create(params)).getUrl(), "billing.stripe.com");
    }

    public String checkoutUrl(Session session) {
        return redirect(session.getUrl(), "checkout.stripe.com");
    }

    public String webhookCustomer(byte[] body, String signature) {
        requireEnabled();
        if (signature == null || body.length == 0 || body.length > 1_048_576) {
            throw new ValidationException("Invalid Stripe webhook request");
        }
        String payload = new String(body, StandardCharsets.UTF_8);
        com.stripe.model.Event event;
        try {
            event = Webhook.constructEvent(payload, signature, signingSecret);
        } catch (SignatureVerificationException | RuntimeException ex) {
            throw new ValidationException("Invalid Stripe webhook or signature");
        }
        if (event == null || !Boolean.valueOf(live).equals(event.getLivemode())) {
            throw new ValidationException("Stripe event mode does not match the configured mode");
        }
        if (event.getType() == null || !EVENTS.contains(event.getType())) return null;
        try {
            var customer = json.readTree(payload).path("data").path("object").path("customer").asText();
            return customer.startsWith("cus_") ? customer : null;
        } catch (IOException ex) {
            throw new ValidationException("Invalid Stripe event payload");
        }
    }

    private void requireEnabled() {
        if (!enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Stripe billing is not configured");
    }

    private <T> T call(StripeCall<T> operation) {
        requireEnabled();
        try {
            return operation.execute();
        } catch (StripeException ex) {
            log.warn("Stripe request failed (status {}, request id {})", ex.getStatusCode(), ex.getRequestId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe is temporarily unavailable for this action");
        }
    }

    private static RequestOptions options(String key) {
        return RequestOptions.builder().setIdempotencyKey(key).build();
    }

    private static String redirect(String url, String host) {
        if (url == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe did not provide a redirect URL");
        URI target = URI.create(url);
        if (!"https".equals(target.getScheme()) || !host.equals(target.getHost()) || target.getUserInfo() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stripe returned an unexpected redirect URL");
        }
        return url;
    }

    private static void validateOrigin(URI origin, boolean live) {
        boolean local = Set.of("localhost", "127.0.0.1").contains(origin.getHost() == null ? "" : origin.getHost());
        if (origin.getHost() == null || origin.getUserInfo() != null || origin.getRawQuery() != null
                || origin.getRawFragment() != null || !origin.getRawPath().isEmpty()
                || (!"https".equals(origin.getScheme()) && (live || !local || !"http".equals(origin.getScheme())))) {
            throw new IllegalArgumentException("Set a trusted billing origin without a path, using HTTPS outside local test mode");
        }
    }

    @FunctionalInterface
    private interface StripeCall<T> {
        T execute() throws StripeException;
    }
}
