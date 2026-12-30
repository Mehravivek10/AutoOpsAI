package com.autoops.service;

import com.autoops.constants.ResourceType;
import com.autoops.dto.ResourceDTOs;
import com.autoops.entity.ResourceEntity;
import com.autoops.entity.User;
import com.autoops.monitoring.MonitoringLimits;
import com.autoops.repository.UserRepository;
import com.autoops.events.DashboardEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.autoops.repository.ResourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourceServiceTest {

    private ResourceRepository repo;
    private ResourceValidationService validationService;
    private ApplicationEventPublisher events;
    private ResourceService resourceService;

    @BeforeEach
    void setup() {
        repo = mock(ResourceRepository.class);
        validationService = mock(ResourceValidationService.class);
        events = mock(ApplicationEventPublisher.class);
        var users = mock(UserRepository.class);
        when(users.lockById(1L)).thenReturn(java.util.Optional.of(new User()));
        resourceService = new ResourceService(repo, validationService, events, users, new MonitoringLimits(20, 10, 30, org.mockito.Mockito.mock(com.autoops.repository.BillingAccountRepository.class)));
    }

    @Test
    void createResourcePublishesGenerationEvent() {
        ResourceDTOs.CreateResourceRequest req = new ResourceDTOs.CreateResourceRequest();
        req.setResourceName("My Site");
        req.setResourceType(ResourceType.WEBSITE);
        req.setResourceUrl("https://example.com");
        req.setMonitoringFrequency(30);

        ResourceEntity saved = new ResourceEntity();
        saved.setId(UUID.randomUUID());
        saved.setUserId(1L);
        saved.setResourceName(req.getResourceName());

        when(repo.save(any())).thenReturn(saved);

        var res = resourceService.create(req, 1L, "alice");

        assertNotNull(res);
        verify(validationService, times(1)).validateCreate(req.getResourceType(), req.getResourceUrl());
        verify(repo, times(1)).save(any());
        verify(events).publishEvent(new DashboardEvents.ResourceCreated(saved.getId(), saved.getUserId()));
    }
}