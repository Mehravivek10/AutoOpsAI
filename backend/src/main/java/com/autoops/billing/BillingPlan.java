package com.autoops.billing;

public enum BillingPlan {
    STARTER(1), PRO(2), ENTERPRISE(4);

    private final int multiplier;

    BillingPlan(int multiplier) {
        this.multiplier = multiplier;
    }

    public int multiplier() {
        return multiplier;
    }
}
