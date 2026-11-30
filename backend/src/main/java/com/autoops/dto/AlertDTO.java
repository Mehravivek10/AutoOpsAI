package com.autoops.dto;

import java.util.UUID;

public class AlertDTO {
  public record CreateRequest(UUID resourceId, String ruleName, String metricType, String operator, Double threshold) {}
  public record Response(UUID id, UUID resourceId, String ruleName, String metricType, String operator, Double threshold, Boolean enabled) {}
}

