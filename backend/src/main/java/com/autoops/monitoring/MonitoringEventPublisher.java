package com.autoops.monitoring;

import com.autoops.constants.WebSocketConstants;
import com.autoops.dto.DashboardProgressEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class MonitoringEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(MonitoringEventPublisher.class);

    private final SimpMessagingTemplate template;

    public MonitoringEventPublisher(SimpMessagingTemplate template) {
        this.template = template;
    }

    public void publishMetricUpdate(String username, UUID resourceId, UUID dashboardId, String metricType, double value) {
        try {
            DashboardProgressEvent ev = new DashboardProgressEvent(dashboardId, resourceId, null, 0, "metric:" + metricType, Instant.now(), "METRIC");
            template.convertAndSendToUser(username, WebSocketConstants.TOPIC_MONITORING_EVENTS, ev);
        } catch (Exception ex) {
            log.warn("Metric notification failed for {}", resourceId);
        }
    }
}

