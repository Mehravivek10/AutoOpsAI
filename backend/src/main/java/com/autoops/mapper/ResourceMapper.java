package com.autoops.mapper;

import com.autoops.dto.ResourceDTOs;
import com.autoops.entity.ResourceEntity;

public final class ResourceMapper {

    private ResourceMapper() {}

    public static ResourceDTOs.ResourceResponse toResponse(ResourceEntity e) {
        if (e == null) return null;
        ResourceDTOs.ResourceResponse r = new ResourceDTOs.ResourceResponse();
        r.setId(e.getId());
        r.setUserId(e.getUserId());
        r.setResourceName(e.getResourceName());
        r.setResourceType(e.getResourceType());
        r.setResourceUrl(e.getResourceUrl());
        r.setMonitoringFrequency(e.getMonitoringFrequency());
        r.setStatus(e.getStatus());
        r.setCreatedAt(e.getCreatedAt());
        r.setUpdatedAt(e.getUpdatedAt());
        r.setFeedChecks(e.getFeedChecks());
        r.setBusinessImpact(e.getBusinessImpact());
        return r;
    }

    public static ResourceEntity fromCreateRequest(ResourceDTOs.CreateResourceRequest req, Long userId, String principal) {
        if (req == null) return null;
        ResourceEntity e = new ResourceEntity();
        e.setUserId(userId);
        e.setResourceName(req.getResourceName());
        e.setResourceType(req.getResourceType());
        e.setResourceUrl(req.getResourceUrl());
        e.setMonitoringFrequency(req.getMonitoringFrequency() != null ? req.getMonitoringFrequency() : 60);
        e.setCreatedBy(principal);
        e.setUpdatedBy(principal);
        return e;
    }

    public static void updateFromRequest(ResourceEntity e, ResourceDTOs.UpdateResourceRequest req, String principal) {
        if (req.getResourceName() != null) e.setResourceName(req.getResourceName());
        if (req.getResourceUrl() != null) e.setResourceUrl(req.getResourceUrl());
        if (req.getMonitoringFrequency() != null) e.setMonitoringFrequency(req.getMonitoringFrequency());
        e.setUpdatedBy(principal);
    }
}

