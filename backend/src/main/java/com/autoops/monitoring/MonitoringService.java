package com.autoops.monitoring;

import com.autoops.constants.ResourceStatus;
import com.autoops.entity.ResourceEntity;
import com.autoops.repository.ResourceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.UUID;

@Service
public class MonitoringService {
    private static final Logger log = LoggerFactory.getLogger(MonitoringService.class);

    private final MonitoringScheduler scheduler;
    private final ResourceRepository resourceRepository;

    public MonitoringService(MonitoringScheduler scheduler, ResourceRepository resourceRepository) {
        this.scheduler = scheduler;
        this.resourceRepository = resourceRepository;
    }

    public void startForResource(UUID resourceId) {
        ResourceEntity resource = resourceRepository.findById(resourceId).orElseThrow(() -> new IllegalArgumentException("Resource not found"));
        scheduler.startMonitoring(resource);
    }

    public void stopForResource(UUID resourceId) {
        scheduler.stopMonitoring(resourceId);
    }

    @PostConstruct
    public void restoreActiveCollectors() {
        resourceRepository.findAll().stream()
                .filter(resource -> resource.getStatus() == ResourceStatus.ACTIVE)
                .forEach(resource -> {
                    try { scheduler.startMonitoring(resource); }
                    catch (Exception ex) { log.warn("Failed to restore monitoring for resource {}", resource.getId(), ex); }
                });
    }
}