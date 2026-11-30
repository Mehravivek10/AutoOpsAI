package com.autoops.strategy;

import com.autoops.entity.DashboardEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.constants.WidgetType;
import com.autoops.test.TestFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

public class ApiDashboardStrategyTest {

    @Test
    public void supports_and_discover_and_generate() {
        ApiDashboardStrategy s = new ApiDashboardStrategy(mock(com.autoops.monitoring.MonitoringService.class));
        ResourceEntity r = TestFixtures.sampleApiResource(null, 11L);

        assertThat(s.supports(com.autoops.constants.ResourceType.API)).isTrue();

        var analysis = s.analyzeResource(r);
        assertThat(analysis).isNotNull();

        List<DashboardGenerationStrategy.WidgetSpec> widgets = s.discoverWidgets(r, analysis);
        assertThat(widgets).hasSize(5);
        assertThat(widgets.stream().map(w -> w.widgetType())).contains(WidgetType.REQUEST_COUNT, WidgetType.ERROR_RATE, WidgetType.RESPONSE_TIME);

        DashboardEntity d = s.generateDashboard(r, widgets);
        assertThat(d).isNotNull();
        assertThat(d.getDashboardType()).isEqualTo(com.autoops.constants.DashboardType.API_MONITORING);
        assertThat(d.getStatus()).isEqualTo(com.autoops.constants.DashboardStatus.CREATING);
    }
}

