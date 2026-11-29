package com.autoops.service;

import com.autoops.dto.DashboardDTOs;
import com.autoops.entity.WidgetEntity;
import com.autoops.mapper.DashboardMapper;
import com.autoops.repository.WidgetRepository;
import com.autoops.strategy.DashboardGenerationStrategy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WidgetGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(WidgetGeneratorService.class);

    private final WidgetRepository widgetRepository;
    private final ObjectMapper objectMapper;

    public WidgetGeneratorService(WidgetRepository widgetRepository, ObjectMapper objectMapper) {
        this.widgetRepository = widgetRepository;
        this.objectMapper = objectMapper;
    }

    public List<WidgetEntity> generateWidgets(UUID dashboardId, List<DashboardGenerationStrategy.WidgetSpec> specs) {
        List<WidgetEntity> created = new ArrayList<>();
        int pos = 0;
        for (DashboardGenerationStrategy.WidgetSpec spec : specs) {
            WidgetEntity w = new WidgetEntity();
            w.setDashboardId(dashboardId);
            w.setWidgetName(spec.name());
            try {
                // serialize structured config map to JSON
                String conf = objectMapper.writeValueAsString(spec.config());
                w.setWidgetConfigurationJson(conf);
            } catch (Exception ex) {
                // fallback to empty JSON
                w.setWidgetConfigurationJson("{}");
            }
            w.setWidgetPosition(pos++);
            // set widget type from spec
            try {
                w.setWidgetType(spec.widgetType());
            } catch (Exception ignored) {}
            widgetRepository.save(w);
            created.add(w);
            log.info("Widget created: dashboardId={} widgetName={}", dashboardId, w.getWidgetName());
        }
        return created;
    }
}

