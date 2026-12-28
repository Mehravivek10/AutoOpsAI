package com.autoops.service;

import com.autoops.constants.ResourceStatus;
import com.autoops.dto.ResourceDTOs;
import com.autoops.dto.FeedChecks;
import com.autoops.dto.BusinessImpact;
import com.autoops.entity.ResourceEntity;
import com.autoops.events.DashboardEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.autoops.exception.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import com.autoops.mapper.ResourceMapper;
import com.autoops.repository.ResourceRepository;
import com.autoops.monitoring.MonitoringLimits;
import com.autoops.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Service
public class ResourceService {

    private static final Logger log = LoggerFactory.getLogger(ResourceService.class);

    private final ResourceRepository repository;
    private final ResourceValidationService validationService;
    private final ApplicationEventPublisher events;
    private final UserRepository users;
    private final MonitoringLimits limits;

    public ResourceService(ResourceRepository repository, ResourceValidationService validationService,
                           ApplicationEventPublisher events, UserRepository users, MonitoringLimits limits) {
        this.repository = repository;
        this.validationService = validationService;
        this.events = events;
        this.users = users;
        this.limits = limits;
    }

    @Transactional
    public ResourceDTOs.ResourceResponse create(ResourceDTOs.CreateResourceRequest req, Long userId, String principal) {
        limits.validateInterval(req.getMonitoringFrequency());
        validationService.validateCreate(req.getResourceType(), req.getResourceUrl());
        lockAccount(userId);
        int maxResources = limits.forUser(userId).maxResources();
        if (repository.countSponsored(userId) >= maxResources) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This account can register up to " + maxResources + " resources");
        }
        requireActiveSlot(userId);
        ResourceEntity entity = ResourceMapper.fromCreateRequest(req, userId, principal);
        var checks = FeedChecks.validate(req.getFeedChecks(), entity.getResourceType());
        entity.setFeedChecks(checks);
        if (checks != null) entity.setFeedChecksRevision(UUID.randomUUID());
        entity.setStatus(ResourceStatus.ACTIVE);
        entity.setMonitoringFrequency(limits.interval(req.getMonitoringFrequency()));
        ResourceEntity saved = repository.save(entity);
        events.publishEvent(new DashboardEvents.ResourceCreated(saved.getId(), saved.getUserId()));
        log.info("Resource created: id={} userId={}", saved.getId(), saved.getUserId());
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse update(UUID id, ResourceDTOs.UpdateResourceRequest req, Long userId, String principal) {
        lockAccount(userId);
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!userId.equals(entity.getUserId())) throw new AccessDeniedException("Forbidden");
        if (req.getResourceUrl() != null) validationService.validateCreate(entity.getResourceType(), req.getResourceUrl());
        limits.validateInterval(req.getMonitoringFrequency());
        boolean restart = req.getResourceUrl() != null || req.getMonitoringFrequency() != null;
        var checks = req.getFeedChecks() == null ? entity.getFeedChecks()
                : FeedChecks.validate(req.getFeedChecks(), entity.getResourceType());
        boolean sourceChanged = req.getResourceUrl() != null && !req.getResourceUrl().equals(entity.getResourceUrl());
        if (sourceChanged || !Objects.equals(checks, entity.getFeedChecks())) {
            entity.setFeedChecks(checks);
            entity.setFeedChecksRevision(checks == null ? null : UUID.randomUUID());
            restart = true;
        }
        ResourceMapper.updateFromRequest(entity, req, principal);
        if (req.getBusinessImpact() != null) {
            entity.setBusinessImpact(req.getBusinessImpact().validated(entity.getResourceType()));
        }
        ResourceEntity saved = repository.save(entity);
        if (restart) {
            events.publishEvent(new DashboardEvents.MonitoringChanged(userId, saved.getId()));
        }
        log.info("Resource updated: id={} userId={}", saved.getId(), saved.getUserId());
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public void delete(UUID id, Long userId) {
        lockAccount(userId);
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!userId.equals(entity.getUserId())) throw new AccessDeniedException("Forbidden");
        repository.delete(entity);
        events.publishEvent(new DashboardEvents.MonitoringChanged(userId, null));
        log.info("Resource deleted: id={} userId={}", id, userId);
    }

    public ResourceDTOs.ResourceResponse getById(UUID id, Long userId) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!userId.equals(entity.getUserId())) throw new AccessDeniedException("Forbidden");
        return ResourceMapper.toResponse(entity);
    }

    public MonitoringLimits.View getLimits(Long userId) {
        return limits.forUser(userId);
    }

    public Page<ResourceEntity> getByUser(Long userId, Pageable pageable) {
        return repository.findByUserId(userId, pageable);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse enable(UUID id, Long userId, String principal) {
        lockAccount(userId);
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!userId.equals(entity.getUserId())) throw new AccessDeniedException("Forbidden");
        if (entity.getStatus() != ResourceStatus.ACTIVE) {
            validationService.validateCreate(entity.getResourceType(), entity.getResourceUrl());
            requireActiveSlot(userId);
        }
        entity.setStatus(ResourceStatus.ACTIVE);
        entity.setUpdatedBy(principal);
        ResourceEntity saved = repository.save(entity);
        events.publishEvent(new DashboardEvents.MonitoringChanged(userId, null));
        log.info("Resource enabled: id={} userId={}", id, userId);
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse disable(UUID id, Long userId, String principal) {
        lockAccount(userId);
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!userId.equals(entity.getUserId())) throw new AccessDeniedException("Forbidden");
        entity.setStatus(ResourceStatus.INACTIVE);
        entity.setUpdatedBy(principal);
        ResourceEntity saved = repository.save(entity);
        events.publishEvent(new DashboardEvents.MonitoringChanged(userId, null));
        log.info("Resource disabled: id={} userId={}", id, userId);
        return ResourceMapper.toResponse(saved);
    }

    private void lockAccount(Long userId) {
        users.lockById(userId).filter(user -> user.isEnabled())
                .orElseThrow(() -> new AccessDeniedException("Forbidden"));
    }

    private void requireActiveSlot(Long userId) {
        int maxActive = limits.forUser(userId).maxActive();
        if (repository.countSponsoredByStatus(userId, ResourceStatus.ACTIVE) >= maxActive) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This account can monitor up to " + maxActive + " active resources");
        }
    }
}
