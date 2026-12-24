package com.autoops.controller;

import com.autoops.billing.BillingPlan;
import com.autoops.billing.BillingService;
import com.autoops.security.AuthUtil;
import com.autoops.web.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/billing")
public class BillingController {
    private final BillingService billing;
    private final AuthUtil auth;

    public BillingController(BillingService billing, AuthUtil auth) {
        this.billing = billing;
        this.auth = auth;
    }

    @GetMapping("/plans")
    public ApiResponse<BillingService.Plans> plans() {
        return ApiResponse.ok("", billing.plans());
    }

    @GetMapping("/account")
    public ApiResponse<BillingService.AccountView> account() {
        return ApiResponse.ok("", billing.status(auth.getCurrentUser().orElseThrow().getId()));
    }

    @PostMapping("/checkout")
    public ApiResponse<Redirect> checkout(@RequestBody Selection selection) {
        var user = auth.getCurrentUser().orElseThrow();
        return ApiResponse.ok("", new Redirect(billing.checkout(user.getId(), selection.plan(), selection.interval())));
    }

    @PostMapping("/portal")
    public ApiResponse<Redirect> portal() {
        return ApiResponse.ok("", new Redirect(billing.portal(auth.getCurrentUser().orElseThrow().getId())));
    }

    @PostMapping("/webhook")
    public void webhook(@RequestBody byte[] body, @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        billing.webhook(body, signature);
    }

    public record Selection(BillingPlan plan, String interval) {}
    public record Redirect(String url) {}
}
