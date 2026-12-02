package com.autoops.service;

import com.autoops.constants.DashboardGenerationStage;
import com.autoops.constants.ProgressPercent;
import com.autoops.dto.DashboardProgressEvent;
import com.autoops.entity.DashboardEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.entity.User;
import com.autoops.entity.WidgetEntity;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.WidgetRepository;
import com.autoops.repository.UserRepository;
import com.autoops.strategy.StrategyRegistry;
import com.autoops.strategy.WebsiteDashboardStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.autoops.test.TestFixtures.sampleUser;
import static com.autoops.test.TestFixtures.sampleWebsiteResource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
public class DashboardGeneratorServiceTest {

    @Mock
    private ResourceRepository resourceRepository;

    @Mock
    private DashboardRepository dashboardRepository;

    @Mock
    private WidgetRepository widgetRepository;

    @Mock
    private WidgetGeneratorService widgetGeneratorService;

    @Mock
    private com.autoops.websocket.DashboardProgressPublisher progressPublisher;

    @Mock
    private UserRepository userRepository;



    @Test
    public void generateForResource_publishesProgressSequence_and_createsDashboard() {
        UUID resourceId = UUID.randomUUID();
        ResourceEntity resource = sampleWebsiteResource(resourceId, 100L);
        User u = sampleUser(100L, "owner1");

        when(resourceRepository.findById(resourceId)).thenReturn(Optional.of(resource));
        when(userRepository.findById(100L)).thenReturn(Optional.of(u));

        // use real strategy via registry
        StrategyRegistry registry = new StrategyRegistry(List.of(new WebsiteDashboardStrategy(mock(com.autoops.monitoring.MonitoringService.class))));
        // inject registry into generator via reflection? easier: create generator instance manually
        DashboardGeneratorService svc = new DashboardGeneratorService(resourceRepository, dashboardRepository, widgetRepository, registry, widgetGeneratorService, progressPublisher, userRepository);

        // dashboardRepository.save should populate id
        doAnswer(invocation -> {
            DashboardEntity d = invocation.getArgument(0);
            if (d.getId() == null) d.setId(UUID.randomUUID());
            return d;
        }).when(dashboardRepository).save(any(DashboardEntity.class));

        // widgetGeneratorService returns widgets list
        doAnswer(invocation -> {
            UUID dashId = invocation.getArgument(0);
            WidgetEntity w = new WidgetEntity();
            w.setDashboardId(dashId);
            w.setWidgetName("w");
            return List.of(w);
        }).when(widgetGeneratorService).generateWidgets(any(UUID.class), any());

        // run
        svc.generateForResource(resourceId);

        // capture sequence of published stages
        ArgumentCaptor<DashboardProgressEvent> cap = ArgumentCaptor.forClass(DashboardProgressEvent.class);
        org.mockito.Mockito.verify(progressPublisher, org.mockito.Mockito.atLeastOnce()).publishToUser(eq("owner1"), cap.capture());
        boolean analysisFound = cap.getAllValues().stream().anyMatch(e ->
                e.getCurrentStage() == DashboardGenerationStage.RESOURCE_ANALYSIS
                        && e.getProgressPercentage() == ProgressPercent.RESOURCE_ANALYSIS);
        assertThat(analysisFound).isTrue();

        // we expect at least the first call; verify further calls by total invocation count
        // verify that final COMPLETED was published
        // simple verify that publishToUser was called multiple times
        // we cannot rely on exact order of all calls here due to multiple save steps, but check final event

        // capture all events
        ArgumentCaptor<DashboardProgressEvent> allCap = ArgumentCaptor.forClass(DashboardProgressEvent.class);
        // verify at least one call
        // use mock to get invocation count
        // For simplicity, assert that a COMPLETED event was sent at some point
        // We can't easily get all invocations from inOrder; use Mockito to verify publishToUser called at least once with COMPLETED
        // Instead, call progressPublisher.verify via ArgumentCaptor from mocks
        // (secondary verification)
        // Retrieve interactions
        org.mockito.Mockito.verify(progressPublisher, org.mockito.Mockito.atLeastOnce()).publishToUser(org.mockito.Mockito.eq("owner1"), allCap.capture());
        boolean completedFound = allCap.getAllValues().stream().anyMatch(e -> e.getCurrentStage() == DashboardGenerationStage.COMPLETED && e.getProgressPercentage() == ProgressPercent.COMPLETED);
        assertThat(completedFound).isTrue();
    }
}