package com.autoops.service;

import com.autoops.entity.WidgetEntity;
import com.autoops.repository.WidgetRepository;
import com.autoops.strategy.DashboardGenerationStrategy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class WidgetGeneratorServiceTest {

    private WidgetRepository widgetRepository;
    private WidgetGeneratorService svc;

    @BeforeEach
    void setup() {
        widgetRepository = mock(WidgetRepository.class);
        svc = new WidgetGeneratorService(widgetRepository, new ObjectMapper());
    }

    @Test
    void generateWidgetsCreatesAndSaves() {
        var spec = new DashboardGenerationStrategy.WidgetSpec("Uptime", com.autoops.constants.WidgetType.UPTIME, com.autoops.util.WidgetConfigBuilder.uptimeConfig("https://example.com"), 0);
        var list = List.of(spec);
        var out = svc.generateWidgets(UUID.randomUUID(), list);
        // verify repository save called
        verify(widgetRepository, atLeastOnce()).save(any(WidgetEntity.class));
    }
}

