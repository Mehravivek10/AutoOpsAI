package com.autoops.dto;

import com.autoops.constants.ResourceType;
import com.autoops.exception.ValidationException;

import java.math.BigDecimal;

public record BusinessImpact(String workflow, BigDecimal operationsPerMinute,
                             Currency currency, BigDecimal valuePerOperation) {
    private static final BigDecimal MAX_RATE_OR_VALUE = new BigDecimal("1000000");

    public enum Currency { USD, EUR, GBP, INR }

    public BusinessImpact validated(ResourceType resourceType) {
        if (workflow == null && operationsPerMinute == null && currency == null && valuePerOperation == null) {
            return null;
        }
        if (resourceType != ResourceType.API) {
            throw new ValidationException("Business impact requires an API resource");
        }
        String name = workflow == null ? "" : workflow.strip();
        if (name.isEmpty() || name.length() > 100 || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new ValidationException("Enter a workflow name of up to 100 characters");
        }
        validateAmount(operationsPerMinute, "Operations per minute");
        if (currency != null || valuePerOperation != null) {
            if (currency == null) {
                throw new ValidationException("Select a currency for the value per operation");
            }
            validateAmount(valuePerOperation, "Value per operation");
        }
        return new BusinessImpact(name, operationsPerMinute, currency, valuePerOperation);
    }

    private static void validateAmount(BigDecimal amount, String label) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_RATE_OR_VALUE) > 0
                || amount.scale() > 2) {
            throw new ValidationException(label + " must be between 0.01 and 1000000, with up to two decimal places");
        }
    }
}
