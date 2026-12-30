package com.autoops.service;

import com.autoops.billing.BillingPlan;
import com.autoops.billing.BillingService;
import com.autoops.billing.StripePayments;
import com.autoops.entity.BillingAccount;
import com.autoops.entity.User;
import com.autoops.monitoring.MonitoringLimits;
import com.autoops.repository.BillingAccountRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.UserRepository;
import com.stripe.model.Price;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BillingServiceTest {
    @Test
    void startsHostedCheckoutWithTheConfiguredPriceAndReusesTheOpenSession() {
        var stripe = mock(StripePayments.class);
        var accounts = mock(BillingAccountRepository.class);
        var users = mock(UserRepository.class);
        var service = new BillingService(stripe, accounts, users, mock(ResourceRepository.class),
                new MonitoringLimits(20, 10, 30, accounts), mock(ApplicationEventPublisher.class),
                mock(TransactionTemplate.class), "price_pro_month", "", "", "");
        var user = new User();
        user.setId(4L);
        when(users.lockById(4L)).thenReturn(Optional.of(user));
        when(stripe.enabled()).thenReturn(true);
        var price = new Price();
        price.setActive(true);
        price.setCurrency("usd");
        price.setUnitAmount(2900L);
        var term = new Price.Recurring();
        term.setInterval("month");
        term.setIntervalCount(1L);
        term.setUsageType("licensed");
        price.setRecurring(term);
        when(stripe.price("price_pro_month")).thenReturn(price);

        var account = new BillingAccount(4L, "cus_example");
        when(accounts.findById(4L)).thenReturn(Optional.of(account));
        when(stripe.subscriptions("cus_example")).thenReturn(List.of());
        var session = new Session();
        session.setId("cs_example");
        session.setStatus("open");
        when(stripe.checkout(eq("cus_example"), eq(4L), eq("price_pro_month"), anyString())).thenReturn(session);
        when(stripe.session(session.getId())).thenReturn(session);
        when(stripe.checkoutUrl(session)).thenReturn("https://checkout.stripe.com/c/pay/cs_example");

        assertThat(service.checkout(4L, BillingPlan.PRO, "month")).startsWith("https://checkout.stripe.com/");
        assertThat(service.checkout(4L, BillingPlan.PRO, "month")).startsWith("https://checkout.stripe.com/");
        verify(stripe, times(1)).checkout(eq("cus_example"), eq(4L), eq("price_pro_month"), anyString());
        assertThat(account.getPlan()).isEqualTo(BillingPlan.STARTER);

        var active = new Subscription();
        active.setStatus("active");
        when(stripe.subscriptions("cus_example")).thenReturn(List.of(active));
        assertThatThrownBy(() -> service.checkout(4L, BillingPlan.PRO, "month"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        assertThatThrownBy(() -> service.checkout(4L, BillingPlan.PRO, "year"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }
}
