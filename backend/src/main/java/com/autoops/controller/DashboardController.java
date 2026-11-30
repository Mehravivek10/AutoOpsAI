package com.autoops.controller;

import com.autoops.constants.ApiPaths;
import com.autoops.dto.DashboardDTOs;
import com.autoops.security.AuthUtil;
import com.autoops.service.DashboardGeneratorService;
import com.autoops.service.DashboardService;
import com.autoops.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.DASHBOARDS)
public class DashboardController {

    private final DashboardGeneratorService generatorService;
    private final DashboardService dashboardService;
    private final AuthUtil authUtil;

    public DashboardController(DashboardGeneratorService generatorService, DashboardService dashboardService, AuthUtil authUtil) {
        this.generatorService = generatorService;
        this.dashboardService = dashboardService;
        this.authUtil = authUtil;
    }

    @PostMapping("/generate/{resourceId}")
    public ResponseEntity<ApiResponse<?>> generate(@PathVariable UUID resourceId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        generatorService.generateForResource(resourceId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("Dashboard generation started", new DashboardDTOs.DashboardCreationResponse(null, "Queued")));
    }

    @GetMapping("/{dashboardId}")
    public ResponseEntity<ApiResponse<?>> getById(@PathVariable UUID dashboardId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var resp = dashboardService.getById(dashboardId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("", resp));
    }

    @GetMapping("/resource/{resourceId}")
    public ResponseEntity<ApiResponse<?>> getByResource(@PathVariable UUID resourceId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var list = dashboardService.getByResource(resourceId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("", list));
    }

    @GetMapping("/{dashboardId}/widgets")
    public ResponseEntity<ApiResponse<?>> getWidgets(@PathVariable UUID dashboardId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var list = dashboardService.getWidgets(dashboardId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("", list));
    }

    @PostMapping("/{dashboardId}/refresh")
    public ResponseEntity<ApiResponse<?>> refresh(@PathVariable UUID dashboardId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var resp = dashboardService.refresh(dashboardId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok(resp.getMessage(), resp));
    }

    @PostMapping("/{dashboardId}/regenerate")
    public ResponseEntity<ApiResponse<?>> regenerate(@PathVariable UUID dashboardId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var resp = dashboardService.regenerate(dashboardId, user.getId());
        return ResponseEntity.ok(ApiResponse.ok(resp.getMessage(), resp));
    }
}