package com.autoops.service;

import com.autoops.dto.DashboardDTOs;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.WidgetEntity;
import com.autoops.exception.ResourceNotFoundException;
import com.autoops.exception.UnauthorizedException;
import com.autoops.mapper.DashboardMapper;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.WidgetRepository;
import com.autoops.monitoring.MonitoringService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DashboardService {

    private final DashboardRepository dashboardRepository;
    private final WidgetRepository widgetRepository;
    private final ResourceRepository resourceRepository;
    private final MonitoringService monitoringService;
    private final DashboardGeneratorService dashboardGeneratorService;

    public DashboardService(DashboardRepository dashboardRepository, WidgetRepository widgetRepository,
                            ResourceRepository resourceRepository, MonitoringService monitoringService,
                            DashboardGeneratorService dashboardGeneratorService) {
        this.dashboardRepository = dashboardRepository;
        this.widgetRepository = widgetRepository;
        this.resourceRepository = resourceRepository;
        this.monitoringService = monitoringService;
        this.dashboardGeneratorService = dashboardGeneratorService;
    }

    public DashboardDTOs.DashboardResponse getById(UUID id, Long userId) {
        DashboardEntity d = dashboardRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        return DashboardMapper.toResponse(d);
    }

    public List<DashboardDTOs.DashboardResponse> getByResource(UUID resourceId, Long userId) {
        var resource = resourceRepository.findById(resourceId).orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        if (!resource.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        return dashboardRepository.findByResourceIdAndUserId(resourceId, userId).stream()
                .map(DashboardMapper::toResponse).toList();
    }

    public List<DashboardDTOs.WidgetResponse> getWidgets(UUID dashboardId, Long userId) {
        DashboardEntity d = dashboardRepository.findById(dashboardId).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        List<WidgetEntity> widgets = widgetRepository.findByDashboardId(dashboardId);
        return DashboardMapper.toWidgetResponses(widgets);
    }

    public void delete(UUID id, Long userId) {
        DashboardEntity d = dashboardRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        monitoringService.stopForResource(d.getResourceId());
        dashboardRepository.delete(d);
    }

    public DashboardDTOs.DashboardCreationResponse refresh(UUID dashboardId, Long userId) {
        DashboardEntity d = dashboardRepository.findById(dashboardId).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        d.setUpdatedAt(Instant.now());
        dashboardRepository.save(d);
        monitoringService.startForResource(d.getResourceId());
        return new DashboardDTOs.DashboardCreationResponse(dashboardId, "Refresh started");
    }

    public DashboardDTOs.DashboardCreationResponse regenerate(UUID dashboardId, Long userId) {
        DashboardEntity d = dashboardRepository.findById(dashboardId).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        for (WidgetEntity widget : widgetRepository.findByDashboardId(dashboardId)) {
            widgetRepository.delete(widget);
        }
        d.setStatus(com.autoops.constants.DashboardStatus.CREATING);
        dashboardRepository.save(d);
        dashboardGeneratorService.generateForResource(d.getResourceId(), userId);
        return new DashboardDTOs.DashboardCreationResponse(dashboardId, "Regeneration started");
    }
}
