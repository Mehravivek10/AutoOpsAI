package com.autoops.dto;

import com.autoops.constants.ResourceStatus;
import com.autoops.constants.ResourceType;

import java.time.Instant;
import java.util.UUID;

public final class ResourceDTOs {

    public static class CreateResourceRequest {
        private FeedChecks feedChecks;

        public FeedChecks getFeedChecks() { return feedChecks; }
        public void setFeedChecks(FeedChecks feedChecks) { this.feedChecks = feedChecks; }

        private String resourceName;
        private ResourceType resourceType;
        private String resourceUrl;
        private Integer monitoringFrequency;

        public String getResourceName() { return resourceName; }
        public void setResourceName(String resourceName) { this.resourceName = resourceName; }

        public ResourceType getResourceType() { return resourceType; }
        public void setResourceType(ResourceType resourceType) { this.resourceType = resourceType; }

        public String getResourceUrl() { return resourceUrl; }
        public void setResourceUrl(String resourceUrl) { this.resourceUrl = resourceUrl; }

        public Integer getMonitoringFrequency() { return monitoringFrequency; }
        public void setMonitoringFrequency(Integer monitoringFrequency) { this.monitoringFrequency = monitoringFrequency; }
    }

    public static class UpdateResourceRequest {
        private BusinessImpact businessImpact;

        public BusinessImpact getBusinessImpact() { return businessImpact; }
        public void setBusinessImpact(BusinessImpact businessImpact) { this.businessImpact = businessImpact; }

        private FeedChecks feedChecks;

        public FeedChecks getFeedChecks() { return feedChecks; }
        public void setFeedChecks(FeedChecks feedChecks) { this.feedChecks = feedChecks; }

        private String resourceName;
        private String resourceUrl;
        private Integer monitoringFrequency;

        public String getResourceName() { return resourceName; }
        public void setResourceName(String resourceName) { this.resourceName = resourceName; }

        public String getResourceUrl() { return resourceUrl; }
        public void setResourceUrl(String resourceUrl) { this.resourceUrl = resourceUrl; }

        public Integer getMonitoringFrequency() { return monitoringFrequency; }
        public void setMonitoringFrequency(Integer monitoringFrequency) { this.monitoringFrequency = monitoringFrequency; }
    }

    public static class ResourceResponse {
        private BusinessImpact businessImpact;

        public BusinessImpact getBusinessImpact() { return businessImpact; }
        public void setBusinessImpact(BusinessImpact businessImpact) { this.businessImpact = businessImpact; }

        private FeedChecks feedChecks;

        public FeedChecks getFeedChecks() { return feedChecks; }
        public void setFeedChecks(FeedChecks feedChecks) { this.feedChecks = feedChecks; }

        private UUID id;
        private Long userId;
        private String resourceName;
        private ResourceType resourceType;
        private String resourceUrl;
        private Integer monitoringFrequency;
        private ResourceStatus status;
        private Instant createdAt;
        private Instant updatedAt;

        // getters and setters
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

        public ResourceStatus getStatus() { return status; }
        public void setStatus(ResourceStatus status) { this.status = status; }

        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

        public Instant getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class ResourceSummaryResponse {
        private UUID id;
        private String resourceName;
        private ResourceType resourceType;
        private ResourceStatus status;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }

        public String getResourceName() { return resourceName; }
        public void setResourceName(String resourceName) { this.resourceName = resourceName; }

        public ResourceType getResourceType() { return resourceType; }
        public void setResourceType(ResourceType resourceType) { this.resourceType = resourceType; }

        public ResourceStatus getStatus() { return status; }
        public void setStatus(ResourceStatus status) { this.status = status; }
    }
}