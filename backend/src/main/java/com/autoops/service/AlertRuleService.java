package com.autoops.service;

import com.autoops.dto.AlertDTO;
import com.autoops.entity.AlertRuleEntity;
import com.autoops.exception.ResourceNotFoundException;
import com.autoops.exception.UnauthorizedException;
import com.autoops.repository.AlertRuleRepository;
import com.autoops.repository.ResourceRepository;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;

@Service
public class AlertRuleService {
  private final AlertRuleRepository repository;
  private final ResourceRepository resourceRepository;

  public AlertRuleService(AlertRuleRepository repository, ResourceRepository resourceRepository) {
    this.repository = repository;
    this.resourceRepository = resourceRepository;
  }

  public AlertRuleEntity create(AlertDTO.CreateRequest request, Long userId) {
    var resource = resourceRepository.findById(request.resourceId()).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
    if (!resource.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
    if (!(request.operator().equals("GT") || request.operator().equals("LT") || request.operator().equals("EQ"))) throw new IllegalArgumentException("Operator must be GT, LT or EQ");
    AlertRuleEntity rule = new AlertRuleEntity();
    rule.setUserId(userId); rule.setResourceId(request.resourceId()); rule.setRuleName(request.ruleName());
    rule.setMetricType(request.metricType()); rule.setOperator(request.operator()); rule.setThreshold(request.threshold());
    return repository.save(rule);
  }

  public List<AlertRuleEntity> list(Long userId) { return repository.findByUserIdAndEnabledTrue(userId); }

  public void delete(UUID id, Long userId) {
    var rule = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert rule not found"));
    if (!rule.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
    repository.delete(rule);
  }
}

