package com.autoops.entity;

import com.autoops.billing.BillingPlan;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "billing_accounts")
public class BillingAccount {
    @Id
    @Column(name = "user_id")
    private Long userId;
    @Column(nullable = false, unique = true, length = 100)
    private String stripeCustomerId;
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private BillingPlan plan = BillingPlan.STARTER;
    @Column(nullable = false, length = 30)
    private String subscriptionStatus = "none";
    private Instant accessUntil;
    @Column(length = 150)
    private String checkoutSessionId;
    @Column(length = 100)
    private String checkoutPriceId;

    protected BillingAccount() {}

    public BillingAccount(Long userId, String stripeCustomerId) {
        this.userId = userId;
        this.stripeCustomerId = stripeCustomerId;
    }

    public Long getUserId() { return userId; }
    public String getStripeCustomerId() { return stripeCustomerId; }
    public BillingPlan getPlan() { return plan; }
    public String getSubscriptionStatus() { return subscriptionStatus; }
    public Instant getAccessUntil() { return accessUntil; }
    public String getCheckoutSessionId() { return checkoutSessionId; }
    public String getCheckoutPriceId() { return checkoutPriceId; }

    public BillingPlan activePlan(Instant now) {
        return accessUntil != null && accessUntil.isAfter(now) ? plan : BillingPlan.STARTER;
    }

    public void updateSubscription(BillingPlan plan, String status, Instant accessUntil) {
        this.plan = plan;
        this.subscriptionStatus = status;
        this.accessUntil = accessUntil;
    }

    public void recordCheckout(String sessionId, String priceId) {
        this.checkoutSessionId = sessionId;
        this.checkoutPriceId = priceId;
    }
}
