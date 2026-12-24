package com.autoops.repository;

import com.autoops.billing.BillingPlan;
import com.autoops.entity.BillingAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BillingAccountRepository extends JpaRepository<BillingAccount, Long> {
    @Query("select b.userId from BillingAccount b where b.stripeCustomerId = :customerId")
    Optional<Long> findUserIdByCustomer(String customerId);

    List<BillingAccount> findTop10ByPlanNotAndAccessUntilLessThanEqualOrderByAccessUntil(
            BillingPlan plan, Instant accessUntil);
}
