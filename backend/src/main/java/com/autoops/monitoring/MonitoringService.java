package com.autoops.monitoring;

import com.autoops.constants.ResourceStatus;
import com.autoops.events.DashboardEvents;
import com.autoops.repository.ResourceRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Service
public class MonitoringService {
    private static final Logger log = LoggerFactory.getLogger(MonitoringService.class);
    private static final Sort OLDEST_FIRST = Sort.by("createdAt", "id");

    private final MonitoringScheduler scheduler;
    private final ResourceRepository resources;
    private final ApplicationEventPublisher events;
    private final MonitoringLimits limits;

    public MonitoringService(MonitoringScheduler scheduler, ResourceRepository resources,
                             ApplicationEventPublisher events, MonitoringLimits limits) {
        this.scheduler = scheduler;
        this.resources = resources;
        this.events = events;
        this.limits = limits;
    }

    public void startForResource(UUID resourceId) {
        resources.findById(resourceId).ifPresent(resource ->
                events.publishEvent(new DashboardEvents.MonitoringChanged(resource.quotaAccount(), null)));
    }

    public void stopForResource(UUID resourceId) {
        scheduler.stopMonitoring(resourceId);
    }

    @TransactionalEventListener(fallbackExecution = true)
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public synchronized void reconcile(DashboardEvents.MonitoringChanged event) {
        var desired = resources.findSponsoredActive(event.userId(), ResourceStatus.ACTIVE,
                PageRequest.of(0, limits.forUser(event.userId()).maxActive(), OLDEST_FIRST)).getContent();
        scheduler.reconcile(event.userId(), event.restartResourceId(), desired);
    }

    @PostConstruct
    public void restoreActiveCollectors() {
        for (var resource : resources.findByStatusOrderByCreatedAtAscIdAsc(ResourceStatus.ACTIVE)) {
            try {
                scheduler.startMonitoring(resource);
            } catch (RuntimeException ex) {
                log.warn("Failed to restore monitoring for resource {}", resource.getId(), ex);
            }
        }
    }
}
