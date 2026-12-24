package com.autoops.controller;

import com.autoops.security.AuthUtil;
import com.autoops.service.WorkspaceOverviewService;
import com.autoops.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspace/overview")
public class WorkspaceOverviewController {
    private final AuthUtil auth;
    private final WorkspaceOverviewService overview;

    public WorkspaceOverviewController(AuthUtil auth, WorkspaceOverviewService overview) {
        this.auth = auth;
        this.overview = overview;
    }

    @GetMapping
    public ApiResponse<WorkspaceOverviewService.Overview> get(@RequestParam(defaultValue = "24h") String range) {
        var user = auth.getCurrentUser().orElseThrow();
        return ApiResponse.ok("", overview.get(user.getId(), range));
    }
}
