package com.autoops.mapper;

import com.autoops.dto.DashboardDTOs;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.WidgetEntity;

import java.util.List;
import java.util.stream.Collectors;

public final class DashboardMapper {
    private DashboardMapper() {}

    public static DashboardDTOs.DashboardResponse toResponse(DashboardEntity e) {
        if (e == null) return null;
        DashboardDTOs.DashboardResponse r = new DashboardDTOs.DashboardResponse();
        r.setId(e.getId());
        r.setResourceId(e.getResourceId());
        r.setUserId(e.getUserId());
        r.setDashboardName(e.getDashboardName());
        r.setDashboardType(e.getDashboardType());
        r.setStatus(e.getStatus());
        r.setCreatedAt(e.getCreatedAt());
        r.setUpdatedAt(e.getUpdatedAt());
        return r;
    }

    public static DashboardDTOs.WidgetResponse toWidgetResponse(WidgetEntity w) {
        if (w == null) return null;
        DashboardDTOs.WidgetResponse r = new DashboardDTOs.WidgetResponse();
        r.setId(w.getId());
        r.setDashboardId(w.getDashboardId());
        r.setWidgetName(w.getWidgetName());
        r.setWidgetType(w.getWidgetType());
        r.setWidgetPosition(w.getWidgetPosition());
        r.setWidgetConfigurationJson(w.getWidgetConfigurationJson());
        return r;
    }

    public static List<DashboardDTOs.WidgetResponse> toWidgetResponses(List<WidgetEntity> widgets) {
        return widgets.stream().map(DashboardMapper::toWidgetResponse).collect(Collectors.toList());
    }
}

