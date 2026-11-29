package com.autoops.controller;

import com.autoops.dto.ResourceDTOs;
import com.autoops.entity.User;
import com.autoops.security.AuthUtil;
import com.autoops.service.ResourceService;
import com.autoops.web.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.ResponseEntity;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourceControllerTest {

    private ResourceService resourceService;
    private AuthUtil authUtil;
    private ResourceController controller;

    @BeforeEach
    void setup() {
        resourceService = mock(ResourceService.class);
        authUtil = mock(AuthUtil.class);
        controller = new ResourceController(resourceService, authUtil);
    }

    @Test
    void createReturnsCreatedResource() {
        User u = new User(); u.setId(1L); u.setUsername("alice");
        when(authUtil.getCurrentUser()).thenReturn(Optional.of(u));

        ResourceDTOs.CreateResourceRequest req = new ResourceDTOs.CreateResourceRequest();
        ResourceDTOs.ResourceResponse resp = new ResourceDTOs.ResourceResponse();
        resp.setResourceName("x");
        when(resourceService.create(any(), eq(1L), eq("alice"))).thenReturn(resp);

        ResponseEntity<?> r = controller.create(req);
        assertEquals(200, r.getStatusCodeValue());
        ApiResponse body = (ApiResponse) r.getBody();
        assertTrue(body.isSuccess());
    }
}

