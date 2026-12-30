package com.autoops.websocket;

import com.autoops.constants.WebSocketConstants;
import com.autoops.dto.DashboardProgressEvent;
import com.autoops.events.DashboardEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DashboardProgressPublisher {
    private static final Logger log = LoggerFactory.getLogger(DashboardProgressPublisher.class);

    private final SimpMessagingTemplate messagingTemplate;

    public DashboardProgressPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener
    public void publishCompletion(DashboardEvents.ProgressReady event) {
        publishToUser(event.username(), event.progress());
    }

    /**
     * Publish progress event to a specific user (by username). Uses user destination to scope.
     */
    public void publishToUser(String username, DashboardProgressEvent event) {
        try {
            messagingTemplate.convertAndSendToUser(username, WebSocketConstants.TOPIC_DASHBOARD_PROGRESS, event);
            log.info("Progress Published to user={} dashboardId={} stage={}", username, event.getDashboardId(), event.getCurrentStage());
        } catch (Exception ex) {
            log.warn("Failed to publish progress to user={}: {}", username, ex.getMessage());
        }
    }
}

