package com.autoops.service;

import com.autoops.entity.DashboardEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.entity.WidgetEntity;
import com.autoops.events.DashboardEvents;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.WidgetRepository;
import com.autoops.strategy.DashboardGenerationStrategy;
import com.autoops.strategy.StrategyRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.UUID;

@Service
public class DashboardGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(DashboardGeneratorService.class);

    private final ResourceRepository resourceRepository;
    private final DashboardRepository dashboardRepository;
    private final WidgetRepository widgetRepository;
    private final StrategyRegistry strategyRegistry;
    private final WidgetGeneratorService widgetGeneratorService;
    private final com.autoops.websocket.DashboardProgressPublisher progressPublisher;
    private final com.autoops.repository.UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public DashboardGeneratorService(ResourceRepository resourceRepository, DashboardRepository dashboardRepository,
                                     WidgetRepository widgetRepository, StrategyRegistry strategyRegistry,
                                     WidgetGeneratorService widgetGeneratorService,
                                     com.autoops.websocket.DashboardProgressPublisher progressPublisher,
                                     com.autoops.repository.UserRepository userRepository,
                                     ApplicationEventPublisher events) {
        this.resourceRepository = resourceRepository;
        this.dashboardRepository = dashboardRepository;
        this.widgetRepository = widgetRepository;
        this.strategyRegistry = strategyRegistry;
        this.widgetGeneratorService = widgetGeneratorService;
        this.progressPublisher = progressPublisher;
        this.userRepository = userRepository;
        this.events = events;
    }

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener
    public void generateAfterCreation(DashboardEvents.ResourceCreated event) {
        generateForResource(event.resourceId(), event.userId());
    }

    @Transactional
    public void generateForResource(UUID resourceId, Long initiatingUserId) {
        log.info("Dashboard generation started for resourceId={}", resourceId);
        ResourceEntity resource = resourceRepository.findById(resourceId)
                .orElseThrow(() -> new com.autoops.exception.ResourceNotFoundException("Resource not found"));
        if (!initiatingUserId.equals(resource.getUserId())) {
            throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        }
        try {
            // identify owner username for user-scoped websocket destination
            String username = userRepository.findById(resource.getUserId()).map(u -> u.getUsername()).orElse(null);

            DashboardGenerationStrategy strategy = strategyRegistry.findFor(resource.getResourceType());

            // RESOURCE_ANALYSIS
            progressPublisher.publishToUser(username, buildProgress(null, resourceId, com.autoops.constants.DashboardGenerationStage.RESOURCE_ANALYSIS, com.autoops.constants.ProgressPercent.RESOURCE_ANALYSIS, com.autoops.constants.ProgressMessages.ANALYZING_RESOURCE, "IN_PROGRESS"));
            var analysis = strategy.analyzeResource(resource);

            // WIDGET_DISCOVERY
            progressPublisher.publishToUser(username, buildProgress(null, resourceId, com.autoops.constants.DashboardGenerationStage.WIDGET_DISCOVERY, com.autoops.constants.ProgressPercent.WIDGET_DISCOVERY, com.autoops.constants.ProgressMessages.DISCOVERING_WIDGETS, "IN_PROGRESS"));
            var specs = strategy.discoverWidgets(resource, analysis);

            // WIDGET_GENERATION
            progressPublisher.publishToUser(username, buildProgress(null, resourceId, com.autoops.constants.DashboardGenerationStage.WIDGET_GENERATION, com.autoops.constants.ProgressPercent.WIDGET_GENERATION, com.autoops.constants.ProgressMessages.GENERATING_WIDGETS, "IN_PROGRESS"));
            DashboardEntity dashboard = strategy.generateDashboard(resource, specs);
            DashboardEntity saved = dashboardRepository.save(dashboard);

            List<WidgetEntity> widgets = widgetGeneratorService.generateWidgets(saved.getId(), specs);
            for (WidgetEntity w : widgets) widgetRepository.save(w);

            // DASHBOARD_CREATION
            progressPublisher.publishToUser(username, buildProgress(saved.getId(), resourceId, com.autoops.constants.DashboardGenerationStage.DASHBOARD_CREATION, com.autoops.constants.ProgressPercent.DASHBOARD_CREATION, com.autoops.constants.ProgressMessages.CREATING_DASHBOARD, "IN_PROGRESS"));

            strategy.initializeMonitoring(saved);

            // MONITORING_SETUP
            progressPublisher.publishToUser(username, buildProgress(saved.getId(), resourceId, com.autoops.constants.DashboardGenerationStage.MONITORING_SETUP, com.autoops.constants.ProgressPercent.MONITORING_SETUP, com.autoops.constants.ProgressMessages.INITIALIZING_MONITORING, "IN_PROGRESS"));

            saved.setStatus(com.autoops.constants.DashboardStatus.ACTIVE);
            dashboardRepository.save(saved);

            var complete = buildProgress(saved.getId(), resourceId, com.autoops.constants.DashboardGenerationStage.COMPLETED,
                    com.autoops.constants.ProgressPercent.COMPLETED, com.autoops.constants.ProgressMessages.DASHBOARD_READY, "COMPLETED");
            events.publishEvent(new DashboardEvents.ProgressReady(username, complete));

            log.info("Dashboard generation completed for dashboardId={} resourceId={}", saved.getId(), resourceId);
        } catch (Exception ex) {
            log.error("Dashboard generation failed for resourceId={}: {}", resourceId, ex.getClass().getSimpleName());
            try {
                var list = dashboardRepository.findByResourceId(resourceId);
                for (DashboardEntity d : list) {
                    d.setStatus(com.autoops.constants.DashboardStatus.FAILED);
                    dashboardRepository.save(d);
                }
                // publish failed progress event to owner if possible
                try {
                    ResourceEntity failedResource = resourceRepository.findById(resourceId).orElse(null);
                    if (failedResource != null) {
                        String username = userRepository.findById(failedResource.getUserId()).map(u -> u.getUsername()).orElse(null);
                        progressPublisher.publishToUser(username, buildProgress(null, resourceId, com.autoops.constants.DashboardGenerationStage.FAILED, com.autoops.constants.ProgressPercent.FAILED, com.autoops.constants.ProgressMessages.DASHBOARD_FAILED + ": " + ex.getClass().getSimpleName(), "FAILED"));
                    }
                } catch (Exception ignore) {}
            } catch (Exception inner) {
                log.warn("Failed to mark dashboards as FAILED for resourceId={}: {}", resourceId, inner.getClass().getSimpleName());
            }
        }
    }

    private com.autoops.dto.DashboardProgressEvent buildProgress(java.util.UUID dashboardId, java.util.UUID resourceId, com.autoops.constants.DashboardGenerationStage stage, int percent, String message, String status) {
        com.autoops.dto.DashboardProgressEvent ev = new com.autoops.dto.DashboardProgressEvent();
        ev.setDashboardId(dashboardId);
        ev.setResourceId(resourceId);
        ev.setCurrentStage(stage);
        ev.setProgressPercentage(percent);
        ev.setMessage(message);
        ev.setTimestamp(java.time.Instant.now());
        ev.setStatus(status);
        return ev;
    }
}