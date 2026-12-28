package com.autoops.organization;

import com.autoops.security.AuthUtil;
import com.autoops.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations/{org}")
class CatalogController {
    private final CatalogService catalog;
    private final AuthUtil auth;

    CatalogController(CatalogService catalog, AuthUtil auth) {
        this.catalog = catalog;
        this.auth = auth;
    }

    private long actor() {
        return auth.getCurrentUser().orElseThrow().getId();
    }

    @PostMapping("/projects")
    public ApiResponse<?> project(@PathVariable UUID org, @Valid @RequestBody OrganizationController.OrganizationName body) {
        return ApiResponse.ok("Project created", catalog.project(org, actor(), body.name()));
    }

    @PostMapping("/projects/{project}/environments")
    public ApiResponse<?> environment(@PathVariable UUID org, @PathVariable UUID project,
                                      @Valid @RequestBody OrganizationController.OrganizationName body) {
        return ApiResponse.ok("Environment created", catalog.environment(org, actor(), project, body.name()));
    }

    @PostMapping("/environments/{environment}/services")
    public ApiResponse<?> service(@PathVariable UUID org, @PathVariable UUID environment,
                                  @Valid @RequestBody Catalog.ServiceInput body) {
        return ApiResponse.ok("Service created", catalog.service(org, actor(), environment, body));
    }

    @PostMapping("/services/{service}/monitors")
    public ApiResponse<?> monitor(@PathVariable UUID org, @PathVariable UUID service,
                                  @Valid @RequestBody Catalog.MonitorInput body) {
        return ApiResponse.ok("Monitor created", catalog.monitor(org, actor(), service, body));
    }

    @PatchMapping("/monitors/{id}")
    public ApiResponse<?> state(@PathVariable UUID org, @PathVariable UUID id, @Valid @RequestBody Catalog.State body) {
        catalog.setActive(org, actor(), id, body.active());
        return ApiResponse.ok("Monitor updated", null);
    }

    @GetMapping("/monitors/{id}/latency")
    public ApiResponse<?> latency(@PathVariable UUID org, @PathVariable UUID id,
                                  @RequestParam Instant from, @RequestParam Instant to) {
        return ApiResponse.ok("", catalog.latency(org, actor(), id, from, to));
    }
}
