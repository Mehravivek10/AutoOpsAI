package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import com.autoops.repository.DashboardRepository;
import com.autoops.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Schedules monitor subscriptions for resources. Keeps collectors per resource.
 */
@Component
public class MonitoringScheduler {
    private static final Logger log = LoggerFactory.getLogger(MonitoringScheduler.class);

    private final Map<UUID, Collector> collectors = new HashMap<>();

    private final MonitoringLimits limits;
    private final HttpProbe probe;

    private final MetricPersistenceService persistenceService;
    private final MonitoringEventPublisher eventPublisher;
    private final UserRepository userRepository;
    private final DashboardRepository dashboardRepository;

    public MonitoringScheduler(MetricPersistenceService persistenceService, MonitoringEventPublisher eventPublisher,
                               UserRepository userRepository, DashboardRepository dashboardRepository,
                               MonitoringLimits limits, HttpProbe probe) {
        this.limits = limits;
        this.probe = probe;
        this.persistenceService = persistenceService;
        this.eventPublisher = eventPublisher;
        this.userRepository = userRepository;
        this.dashboardRepository = dashboardRepository;
    }

    public synchronized void startMonitoring(ResourceEntity resource) {
        UUID rid = resource.getId();
        if (collectors.containsKey(rid)) return;

        long active = collectors.values().stream().filter(collector -> collector.ownerId().equals(resource.quotaAccount())).count();
        if (active >= limits.forUser(resource.quotaAccount()).maxActive()) {
            log.warn("Monitoring quota reached for account {}, skipping resource {}", resource.quotaAccount(), rid);
            return;
        }

        var owner = userRepository.findById(resource.quotaAccount()).filter(user -> user.isEnabled()).orElse(null);
        if (owner == null) {
            return;
        }
        int interval = limits.interval(resource.getMonitoringFrequency());
        Monitor monitor = resource.getResourceType() == com.autoops.constants.ResourceType.WEBSITE
                ? new WebsiteMonitor(probe) : new ApiMonitor(probe);

        MetricCollector collector = new MetricCollector(rid,
                dashboardRepository.findByResourceId(rid).stream().findFirst().map(d -> d.getId()).orElse(null),
                resource.getOrganizationId() == null ? owner.getUsername() : null, persistenceService, eventPublisher);
        collector.subscribe(monitor.monitor(resource, interval));
        collectors.put(rid, new Collector(resource.quotaAccount(), collector));
        log.info("Started monitoring for resourceId={} interval={}s", rid, interval);
    }

    public synchronized void reconcile(Long userId, UUID restartId, List<ResourceEntity> desired) {
        var desiredIds = desired.stream().map(ResourceEntity::getId).collect(Collectors.toSet());
        var toStop = collectors.entrySet().stream()
                .filter(entry -> entry.getValue().ownerId().equals(userId))
                .map(Map.Entry::getKey)
                .filter(id -> id.equals(restartId) || !desiredIds.contains(id))
                .toList();
        toStop.forEach(this::stopMonitoring);
        desired.forEach(this::startMonitoring);
    }

    public synchronized void stopMonitoring(UUID resourceId) {
        Collector collector = collectors.remove(resourceId);
        if (collector != null) {
            collector.monitor().stop();
            log.info("Stopped monitoring for resourceId={}", resourceId);
        }
    }

    private record Collector(Long ownerId, MetricCollector monitor) {}
}