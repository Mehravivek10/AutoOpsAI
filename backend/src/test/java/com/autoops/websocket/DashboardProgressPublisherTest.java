package com.autoops.websocket;

import com.autoops.constants.WebSocketConstants;
import com.autoops.dto.DashboardProgressEvent;
import org.junit.jupiter.api.Test;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class DashboardProgressPublisherTest {

    @Mock
    private SimpMessagingTemplate template;

    @InjectMocks
    private DashboardProgressPublisher publisher;



    @Test
    public void publishToUser_sendsMessage() {
        String username = "alice";
        DashboardProgressEvent ev = new DashboardProgressEvent(UUID.randomUUID(), UUID.randomUUID(), null, 20, "msg", Instant.now(), "IN_PROGRESS");

        publisher.publishToUser(username, ev);

        verify(template).convertAndSendToUser(username, WebSocketConstants.TOPIC_DASHBOARD_PROGRESS, ev);
    }

    @Test
    public void publishToUser_handlesExceptionGracefully() {
        String username = "bob";
        DashboardProgressEvent ev = new DashboardProgressEvent(UUID.randomUUID(), UUID.randomUUID(), null, 0, "err", Instant.now(), "FAILED");
        doThrow(new RuntimeException("boom")).when(template).convertAndSendToUser(username, WebSocketConstants.TOPIC_DASHBOARD_PROGRESS, ev);

        // should not throw
        publisher.publishToUser(username, ev);

        verify(template).convertAndSendToUser(username, WebSocketConstants.TOPIC_DASHBOARD_PROGRESS, ev);
    }
}

