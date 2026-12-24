package com.autoops.billing;

import com.autoops.constants.ResourceStatus;
import com.autoops.entity.BillingAccount;
import com.autoops.events.DashboardEvents;
import com.autoops.monitoring.MonitoringLimits;
import com.autoops.repository.BillingAccountRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.UserRepository;
import com.stripe.model.Subscription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class BillingService {
    private static final Logger log = LoggerFactory.getLogger(BillingService.class);
    private static final Set<String> TERMINAL = Set.of("canceled", "incomplete_expired");
    private static final Set<String> ENTITLED = Set.of("active", "trialing");
    private static final Sort OLDEST = Sort.by("createdAt", "id");

    private final StripePayments stripe;
    private final BillingAccountRepository accounts;
    private final UserRepository users;
    private final ResourceRepository resources;
    private final MonitoringLimits limits;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;
    private final List<Offer> offers;
    private volatile CachedPlans cached;

    public BillingService(StripePayments stripe, BillingAccountRepository accounts, UserRepository users,
                          ResourceRepository resources, MonitoringLimits limits, ApplicationEventPublisher events,
                          TransactionTemplate transactions,
                          @Value("${app.billing.pro-month-price}") String proMonth,
                          @Value("${app.billing.pro-year-price}") String proYear,
                          @Value("${app.billing.enterprise-month-price}") String enterpriseMonth,
                          @Value("${app.billing.enterprise-year-price}") String enterpriseYear) {
        this.stripe = stripe;
        this.accounts = accounts;
        this.users = users;
        this.resources = resources;
        this.limits = limits;
        this.events = events;
        this.transactions = transactions;
        offers = List.of(new Offer(BillingPlan.PRO, "month", proMonth), new Offer(BillingPlan.PRO, "year", proYear),
                new Offer(BillingPlan.ENTERPRISE, "month", enterpriseMonth), new Offer(BillingPlan.ENTERPRISE, "year", enterpriseYear));
        var ids = offers.stream().map(Offer::priceId).filter(id -> !id.isBlank()).toList();
        if (ids.stream().anyMatch(id -> !id.startsWith("price_")) || ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("Configure a distinct Stripe Price ID for each advertised plan and term");
        }
    }

    public synchronized Plans plans() {
        var now = Instant.now();
        if (cached != null && cached.validUntil().isAfter(now)) return cached.plans();

        var prices = new ArrayList<PriceView>();
        if (stripe.enabled()) {
            for (var offer : offers) {
                if (offer.priceId().isBlank()) continue;
                try {
                    var price = stripe.price(offer.priceId());
                    if (Boolean.TRUE.equals(price.getActive()) && price.getUnitAmount() != null
                            && price.getRecurring() != null && offer.interval().equals(price.getRecurring().getInterval())
                            && Long.valueOf(1).equals(price.getRecurring().getIntervalCount())
                            && "licensed".equals(price.getRecurring().getUsageType())
                            && price.getUnitAmount() > 0 && price.getCurrency() != null) {
                        var currency = Currency.getInstance(price.getCurrency().toUpperCase(Locale.ROOT));
                        int decimalPlaces = "isk".equalsIgnoreCase(price.getCurrency()) || "ugx".equalsIgnoreCase(price.getCurrency())
                                ? 2 : currency.getDefaultFractionDigits();
                        prices.add(new PriceView(offer.plan(), offer.interval(), currency.getCurrencyCode(),
                                price.getUnitAmount(), decimalPlaces));
                    }
                } catch (ResponseStatusException | IllegalArgumentException ex) {
                    log.warn("Unable to load configured price for {} {}", offer.plan(), offer.interval());
                }
            }
        }
        var result = new Plans(stripe.enabled(), stripe.testMode(), java.util.Arrays.stream(BillingPlan.values())
                .map(plan -> new PlanView(plan, limits.forPlan(plan), prices.stream().filter(price -> price.plan() == plan).toList()))
                .toList());
        cached = new CachedPlans(now.plusSeconds(120), result);
        return result;
    }

    @Transactional(readOnly = true)
    public AccountView status(Long userId) {
        return accounts.findById(userId).map(account -> new AccountView(account.activePlan(Instant.now()),
                account.getSubscriptionStatus(), account.getAccessUntil(), stripe.enabled()))
                .orElseGet(() -> new AccountView(BillingPlan.STARTER, "none", null, false));
    }

    @Transactional
    public String checkout(Long userId, BillingPlan plan, String interval) {
        var offer = offers.stream().filter(item -> item.plan() == plan && item.interval().equals(interval))
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a paid plan and billing term"));
        if (plans().items().stream().flatMap(item -> item.prices().stream())
                .noneMatch(price -> price.plan() == plan && price.interval().equals(interval))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Checkout is not available for this plan and term");
        }

        var user = users.lockById(userId).filter(item -> item.isEnabled()).orElseThrow(() -> new AccessDeniedException("Forbidden"));
        var account = accounts.findById(userId).orElseGet(() -> {
            String customer = stripe.createCustomer(userId, "autoops-customer-" + userId + "-" + user.getCreatedAt());
            return accounts.save(new BillingAccount(userId, customer));
        });
        if (stripe.subscriptions(account.getStripeCustomerId()).stream()
                .anyMatch(subscription -> !TERMINAL.contains(subscription.getStatus()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Manage your existing subscription in the Stripe customer portal");
        }
        String previous = account.getCheckoutSessionId();
        if (previous != null) {
            var session = stripe.session(previous);
            if ("open".equals(session.getStatus())) {
                if (offer.priceId().equals(account.getCheckoutPriceId())) return stripe.checkoutUrl(session);
                stripe.expire(previous);
            }
        }
        String key = "autoops-checkout-" + account.getStripeCustomerId() + "-" + (previous == null ? "initial" : previous) + "-" + offer.priceId();
        var session = stripe.checkout(account.getStripeCustomerId(), userId, offer.priceId(), key);
        String url = stripe.checkoutUrl(session);
        account.recordCheckout(session.getId(), offer.priceId());
        return url;
    }

    public String portal(Long userId) {
        var account = accounts.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Start a subscription before opening the billing portal"));
        return stripe.portal(account.getStripeCustomerId());
    }

    public void webhook(byte[] payload, String signature) {
        String customer = stripe.webhookCustomer(payload, signature);
        if (customer != null) accounts.findUserIdByCustomer(customer).ifPresent(this::reconcile);
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT5M")
    public void reconcileExpiredAccess() {
        if (!stripe.enabled()) return;
        for (var account : accounts.findTop10ByPlanNotAndAccessUntilLessThanEqualOrderByAccessUntil(
                BillingPlan.STARTER, Instant.now())) {
            try {
                reconcile(account.getUserId());
            } catch (ResponseStatusException ex) {
                log.warn("Unable to refresh expired billing entitlement for account {}", account.getUserId());
            }
        }
    }

    private void reconcile(Long userId) {
        transactions.executeWithoutResult(transaction -> {
            if (users.lockById(userId).isEmpty()) return;
            var account = accounts.findById(userId).orElse(null);
            if (account == null) return;
            var subscriptions = stripe.subscriptions(account.getStripeCustomerId());
            var selected = entitlement(subscriptions);
            var status = subscriptions.stream().filter(item -> !TERMINAL.contains(item.getStatus()))
                    .map(Subscription::getStatus).findFirst().orElse(subscriptions.isEmpty() ? "none" : "canceled");
            var previous = account.getPlan();
            account.updateSubscription(selected.plan(), selected.plan() == BillingPlan.STARTER ? status : selected.status(),
                    selected.until());
            if (previous != selected.plan()) {
                var active = resources.findByUserIdAndStatus(userId, ResourceStatus.ACTIVE, OLDEST);
                active.stream().skip(limits.forPlan(selected.plan()).maxActive())
                        .forEach(resource -> resource.setStatus(ResourceStatus.INACTIVE));
                events.publishEvent(new DashboardEvents.MonitoringChanged(userId, null));
            }
        });
    }

    private Entitlement entitlement(List<Subscription> subscriptions) {
        var now = Instant.now();
        var selected = new Entitlement(BillingPlan.STARTER, "none", null);
        for (var subscription : subscriptions) {
            if (!ENTITLED.contains(subscription.getStatus()) || subscription.getItems() == null) continue;
            for (var item : subscription.getItems().getData()) {
                if (item.getPrice() == null || item.getCurrentPeriodEnd() == null) continue;
                var until = Instant.ofEpochSecond(item.getCurrentPeriodEnd());
                if (!until.isAfter(now)) continue;
                for (var offer : offers) {
                    if (!offer.priceId().isBlank() && offer.priceId().equals(item.getPrice().getId())
                            && (offer.plan().ordinal() > selected.plan().ordinal()
                                || (offer.plan() == selected.plan() && until.isAfter(selected.until())))) {
                        selected = new Entitlement(offer.plan(), subscription.getStatus(), until);
                    }
                }
            }
        }
        return selected;
    }

    private record Offer(BillingPlan plan, String interval, String priceId) {}
    private record CachedPlans(Instant validUntil, Plans plans) {}
    private record Entitlement(BillingPlan plan, String status, Instant until) {}

    public record PriceView(BillingPlan plan, String interval, String currency, long amount, int decimalPlaces) {}
    public record PlanView(BillingPlan plan, MonitoringLimits.View limits, List<PriceView> prices) {}
    public record Plans(boolean configured, boolean testMode, List<PlanView> items) {}
    public record AccountView(BillingPlan plan, String subscriptionStatus, Instant accessUntil, boolean portalAvailable) {}
}
