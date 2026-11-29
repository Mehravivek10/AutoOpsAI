package com.autoops.websocket;

import com.autoops.dto.DashboardProgressEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class DashboardWebSocketService {
    private static final Logger log = LoggerFactory.getLogger(DashboardWebSocketService.class);

    private final SimpMessagingTemplate template;

    public DashboardWebSocketService(SimpMessagingTemplate template) {
        this.template = template;
    }

    public void sendProgressToUser(String username, DashboardProgressEvent event) {
        template.convertAndSendToUser(username, "/queue/dashboard-progress", event);
        log.info("Progress sent to user={}, dashboardId={}", username, event.getDashboardId());
    }
}