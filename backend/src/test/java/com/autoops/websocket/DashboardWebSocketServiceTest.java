package com.autoops.websocket;

import com.autoops.dto.DashboardProgressEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class DashboardWebSocketServiceTest {

    @Mock
    private SimpMessagingTemplate template;

    @InjectMocks
    private DashboardWebSocketService service;

    @Test
    public void sendProgressToUser_sendsWithHeaders() {
        String username = "alice";
        DashboardProgressEvent ev = new DashboardProgressEvent(UUID.randomUUID(), UUID.randomUUID(), null, 20, "msg", Instant.now(), "IN_PROGRESS");

        service.sendProgressToUser(username, ev);

        // verify underlying template used (destination and payload)
        verify(template).convertAndSendToUser(org.mockito.Mockito.eq(username), org.mockito.Mockito.eq("/queue/dashboard-progress"), org.mockito.Mockito.eq(ev));
    }
}

