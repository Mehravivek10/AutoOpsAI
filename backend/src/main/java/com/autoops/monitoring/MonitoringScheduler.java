package com.autoops.monitoring;

import com.autoops.constants.MonitoringConstants;
import com.autoops.entity.ResourceEntity;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.UserRepository;
import com.autoops.service.DashboardService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Schedules monitor subscriptions for resources. Keeps collectors per resource.
 */
@Component
public class MonitoringScheduler {
    private static final Logger log = LoggerFactory.getLogger(MonitoringScheduler.class);

    private final Map<UUID, MetricCollector> collectors = new ConcurrentHashMap<>();

    private final MetricPersistenceService persistenceService;
    private final MonitoringEventPublisher eventPublisher;
    private final UserRepository userRepository;
    private final DashboardRepository dashboardRepository;

    public MonitoringScheduler(MetricPersistenceService persistenceService, MonitoringEventPublisher eventPublisher, UserRepository userRepository, DashboardRepository dashboardRepository) {
        this.persistenceService = persistenceService;
        this.eventPublisher = eventPublisher;
        this.userRepository = userRepository;
        this.dashboardRepository = dashboardRepository;
    }

    public void startMonitoring(ResourceEntity resource) {
        UUID rid = resource.getId();
        if (collectors.containsKey(rid)) return;

        int interval = resource.getMonitoringFrequency() == null ? MonitoringConstants.DEFAULT_WEBSITE_INTERVAL : resource.getMonitoringFrequency();
        interval = Math.max(10, interval);

        Monitor monitor = resource.getResourceType() == com.autoops.constants.ResourceType.WEBSITE ? new WebsiteMonitor() : new ApiMonitor();

        String username = userRepository.findById(resource.getUserId()).map(u -> u.getUsername()).orElse("unknown");

        MetricCollector collector = new MetricCollector(rid,
                dashboardRepository.findByResourceId(rid).stream().findFirst().map(d -> d.getId()).orElse(null),
                username, persistenceService, eventPublisher);
        collector.subscribe(monitor.monitor(resource, interval));
        collectors.put(rid, collector);
        log.info("Started monitoring for resourceId={} interval={}s", rid, interval);
    }

    public void stopMonitoring(UUID resourceId) {
        MetricCollector c = collectors.remove(resourceId);
        if (c != null) c.stop();
        log.info("Stopped monitoring for resourceId={}", resourceId);
    }
}