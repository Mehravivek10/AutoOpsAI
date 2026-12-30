package com.autoops.controller;

import com.autoops.constants.ApiPaths;
import com.autoops.dto.ResourceDTOs;
import com.autoops.security.AuthUtil;
import com.autoops.service.ResourceService;
import com.autoops.web.ApiResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.RESOURCES)
public class ResourceController {

    private final ResourceService resourceService;
    private final AuthUtil authUtil;

    public ResourceController(ResourceService resourceService, AuthUtil authUtil) {
        this.resourceService = resourceService;
        this.authUtil = authUtil;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<?>> create(@RequestBody ResourceDTOs.CreateResourceRequest req) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var res = resourceService.create(req, user.getId(), user.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Resource created successfully", res));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> update(@PathVariable UUID id, @RequestBody ResourceDTOs.UpdateResourceRequest req) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var res = resourceService.update(id, req, user.getId(), user.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Resource updated successfully", res));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> delete(@PathVariable UUID id) {
        var user = authUtil.getCurrentUser().orElseThrow();
        resourceService.delete(id, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("Resource deleted successfully", null));
    }

    @GetMapping("/limits")
    public ResponseEntity<ApiResponse<?>> limits() {
        return ResponseEntity.ok(ApiResponse.ok("", resourceService.getLimits(authUtil.getCurrentUser().orElseThrow().getId())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> getById(@PathVariable UUID id) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var res = resourceService.getById(id, user.getId());
        return ResponseEntity.ok(ApiResponse.ok("", res));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<?>> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var user = authUtil.getCurrentUser().orElseThrow();
        Page<?> p = resourceService.getByUser(user.getId(), PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.ok("", p));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<?>> listByUser(@PathVariable Long userId, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var user = authUtil.getCurrentUser().orElseThrow();
        if (!user.getId().equals(userId)) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        Page<?> p = resourceService.getByUser(user.getId(), PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.ok("", p));
    }

    @PatchMapping("/{id}/enable")
    public ResponseEntity<ApiResponse<?>> enable(@PathVariable UUID id) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var res = resourceService.enable(id, user.getId(), user.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Resource enabled", res));
    }

    @PatchMapping("/{id}/disable")
    public ResponseEntity<ApiResponse<?>> disable(@PathVariable UUID id) {
        var user = authUtil.getCurrentUser().orElseThrow();
        var res = resourceService.disable(id, user.getId(), user.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Resource disabled", res));
    }
}

