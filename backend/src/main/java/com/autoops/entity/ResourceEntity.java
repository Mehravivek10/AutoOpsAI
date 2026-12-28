package com.autoops.entity;

import com.autoops.constants.ResourceStatus;
import com.autoops.constants.ResourceType;
import com.autoops.dto.FeedChecks;
import com.autoops.dto.BusinessImpact;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resources")
public class ResourceEntity {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id = UUID.randomUUID();

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "service_id")
    private UUID serviceId;

    @Column(name = "sponsor_id")
    private Long sponsorId;

    public void assignService(UUID organizationId, UUID serviceId, Long sponsorId) {
        this.organizationId = organizationId;
        this.serviceId = serviceId;
        this.sponsorId = sponsorId;
    }

    public UUID getOrganizationId() { return organizationId; }
    public Long quotaAccount() { return sponsorId == null ? userId : sponsorId; }

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "resource_name", nullable = false)
    private String resourceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false)
    private ResourceType resourceType;

    @Column(name = "resource_url", nullable = false, columnDefinition = "text")
    private String resourceUrl;

    @Column(name = "monitoring_frequency")
    private Integer monitoringFrequency = 60;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "feed_checks")
    private FeedChecks feedChecks;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "business_impact")
    private BusinessImpact businessImpact;

    @Column(name = "feed_checks_revision")
    private UUID feedChecksRevision;

    @Enumerated(EnumType.STRING)
    private ResourceStatus status = ResourceStatus.PENDING;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "updated_by")
    private String updatedBy;

    // Getters and setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getResourceName() { return resourceName; }
    public void setResourceName(String resourceName) { this.resourceName = resourceName; }

    public ResourceType getResourceType() { return resourceType; }
    public void setResourceType(ResourceType resourceType) { this.resourceType = resourceType; }

    public String getResourceUrl() { return resourceUrl; }
    public void setResourceUrl(String resourceUrl) { this.resourceUrl = resourceUrl; }

    public Integer getMonitoringFrequency() { return monitoringFrequency; }
    public void setMonitoringFrequency(Integer monitoringFrequency) { this.monitoringFrequency = monitoringFrequency; }

    public FeedChecks getFeedChecks() { return feedChecks; }
    public void setFeedChecks(FeedChecks feedChecks) { this.feedChecks = feedChecks; }

    public BusinessImpact getBusinessImpact() { return businessImpact; }
    public void setBusinessImpact(BusinessImpact businessImpact) { this.businessImpact = businessImpact; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public UUID getFeedChecksRevision() { return feedChecksRevision; }
    public void setFeedChecksRevision(UUID revision) { this.feedChecksRevision = revision; }

    public ResourceStatus getStatus() { return status; }
    public void setStatus(ResourceStatus status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}