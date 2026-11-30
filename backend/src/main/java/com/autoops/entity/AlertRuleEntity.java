package com.autoops.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "alert_rules")
public class AlertRuleEntity {
  @Id @Column(columnDefinition = "uuid") private UUID id = UUID.randomUUID();
  @Column(name="user_id", nullable=false) private Long userId;
  @Column(name="resource_id", columnDefinition="uuid", nullable=false) private UUID resourceId;
  @Column(name="rule_name", nullable=false) private String ruleName;
  @Column(name="metric_type", nullable=false) private String metricType;
  @Column(nullable=false) private String operator;
  @Column(nullable=false) private Double threshold;
  @Column(nullable=false) private Boolean enabled = true;
  @Column(name="created_at", nullable=false) private Instant createdAt = Instant.now();

  public UUID getId(){return id;} public void setId(UUID id){this.id=id;}
  public Long getUserId(){return userId;} public void setUserId(Long userId){this.userId=userId;}
  public UUID getResourceId(){return resourceId;} public void setResourceId(UUID resourceId){this.resourceId=resourceId;}
  public String getRuleName(){return ruleName;} public void setRuleName(String ruleName){this.ruleName=ruleName;}
  public String getMetricType(){return metricType;} public void setMetricType(String metricType){this.metricType=metricType;}
  public String getOperator(){return operator;} public void setOperator(String operator){this.operator=operator;}
  public Double getThreshold(){return threshold;} public void setThreshold(Double threshold){this.threshold=threshold;}
  public Boolean getEnabled(){return enabled;} public void setEnabled(Boolean enabled){this.enabled=enabled;}
  public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant createdAt){this.createdAt=createdAt;}
}

