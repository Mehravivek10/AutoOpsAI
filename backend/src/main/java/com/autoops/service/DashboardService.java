package com.autoops.service;

import com.autoops.dto.DashboardDTOs;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.WidgetEntity;
import com.autoops.exception.ResourceNotFoundException;
import com.autoops.exception.UnauthorizedException;
import com.autoops.mapper.DashboardMapper;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.WidgetRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class DashboardService {

    private final DashboardRepository dashboardRepository;
    private final WidgetRepository widgetRepository;

    public DashboardService(DashboardRepository dashboardRepository, WidgetRepository widgetRepository) {
        this.dashboardRepository = dashboardRepository;
        this.widgetRepository = widgetRepository;
    }

    public DashboardDTOs.DashboardResponse getById(UUID id, Long userId) {
        DashboardEntity d = dashboardRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Dashboard not found"));
        if (!d.getUserId().equals(userId)) throw new UnauthorizedException("Not authorized");
        return DashboardMapper.toResponse(d);
    }

    public List<DashboardDTOs.DashboardResponse> getByResource(UUID resourceId) {
        var list = dashboardRepository.findByResourceId(resourceId);
        return list.stream().map(DashboardMapper::toResponse).toList();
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
        dashboardRepository.delete(d);
    }

    public DashboardDTOs.DashboardCreationResponse refresh(UUID dashboardId) {
        // placeholder to refresh dashboard metadata or widgets
        return new DashboardDTOs.DashboardCreationResponse(dashboardId, "Refresh queued");
    }

    public DashboardDTOs.DashboardCreationResponse regenerate(UUID dashboardId) {
        // placeholder - in production, this should trigger regeneration via DashboardGeneratorService
        return new DashboardDTOs.DashboardCreationResponse(dashboardId, "Regeneration queued");
    }
}

