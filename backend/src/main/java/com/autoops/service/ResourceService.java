package com.autoops.service;

import com.autoops.constants.ResourceStatus;
import com.autoops.dto.ResourceDTOs;
import com.autoops.entity.ResourceEntity;
import com.autoops.exception.ResourceNotFoundException;
import com.autoops.exception.UnauthorizedException;
import com.autoops.mapper.ResourceMapper;
import com.autoops.repository.ResourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ResourceService {

    private static final Logger log = LoggerFactory.getLogger(ResourceService.class);

    private final ResourceRepository repository;
    private final ResourceValidationService validationService;
    private final DashboardGeneratorService dashboardGeneratorService;

    public ResourceService(ResourceRepository repository, ResourceValidationService validationService, DashboardGeneratorService dashboardGeneratorService) {
        this.repository = repository;
        this.validationService = validationService;
        this.dashboardGeneratorService = dashboardGeneratorService;
    }

    @Transactional
    public ResourceDTOs.ResourceResponse create(ResourceDTOs.CreateResourceRequest req, Long userId, String principal) {
        validationService.validateCreate(req.getResourceType(), req.getResourceUrl());
        ResourceEntity entity = ResourceMapper.fromCreateRequest(req, userId, principal);
        ResourceEntity saved = repository.save(entity);
        // kick off dashboard generation asynchronously
        try {
            dashboardGeneratorService.generateForResource(saved.getId());
        } catch (Exception ex) {
            log.warn("Failed to trigger dashboard generation for resource {}: {}", saved.getId(), ex.getMessage());
        }
        log.info("Resource created: id={} userId={}", saved.getId(), saved.getUserId());
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse update(UUID id, ResourceDTOs.UpdateResourceRequest req, Long userId, String principal) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!entity.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        ResourceMapper.updateFromRequest(entity, req, principal);
        ResourceEntity saved = repository.save(entity);
        log.info("Resource updated: id={} userId={}", saved.getId(), saved.getUserId());
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public void delete(UUID id, Long userId) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!entity.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        repository.delete(entity);
        log.info("Resource deleted: id={} userId={}", id, userId);
    }

    public ResourceDTOs.ResourceResponse getById(UUID id, Long userId) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!entity.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        return ResourceMapper.toResponse(entity);
    }

    public Page<ResourceEntity> getAll(Pageable pageable) {
        return repository.findAll(pageable);
    }

    public Page<ResourceEntity> getByUser(Long userId, Pageable pageable) {
        return repository.findByUserId(userId, pageable);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse enable(UUID id, Long userId, String principal) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!entity.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        entity.setStatus(ResourceStatus.ACTIVE);
        entity.setUpdatedBy(principal);
        ResourceEntity saved = repository.save(entity);
        log.info("Resource enabled: id={} userId={}", id, userId);
        return ResourceMapper.toResponse(saved);
    }

    @Transactional
    public ResourceDTOs.ResourceResponse disable(UUID id, Long userId, String principal) {
        ResourceEntity entity = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!entity.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        entity.setStatus(ResourceStatus.INACTIVE);
        entity.setUpdatedBy(principal);
        ResourceEntity saved = repository.save(entity);
        log.info("Resource disabled: id={} userId={}", id, userId);
        return ResourceMapper.toResponse(saved);
    }
}

