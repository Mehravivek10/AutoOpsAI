package com.autoops.organization;

import com.autoops.security.AuthUtil;
import com.autoops.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {
    private final OrganizationService organizations;
    private final AuthUtil auth;

    public OrganizationController(OrganizationService organizations, AuthUtil auth) {
        this.organizations = organizations;
        this.auth = auth;
    }

    @GetMapping
    public ApiResponse<?> list() {
        return ApiResponse.ok("", organizations.list(actor()));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody OrganizationName body) {
        return ApiResponse.ok("Organization created", organizations.createTeam(body.name(), actor()));
    }

    @GetMapping("/{id}")
    public ApiResponse<?> workspace(@PathVariable UUID id) {
        return ApiResponse.ok("", organizations.workspace(id, actor()));
    }

    @PatchMapping("/{id}")
    public ApiResponse<?> rename(@PathVariable UUID id, @Valid @RequestBody OrganizationName body) {
        organizations.rename(id, actor(), body.name());
        return ApiResponse.ok("Organization updated", null);
    }

    @PostMapping("/{id}/members")
    public ApiResponse<?> addMember(@PathVariable UUID id, @Valid @RequestBody NewMember body) {
        organizations.addMember(id, actor(), body.username(), body.role());
        return ApiResponse.ok("Member added", null);
    }

    @PatchMapping("/{id}/members/{memberId}")
    public ApiResponse<?> updateRole(@PathVariable UUID id, @PathVariable long memberId, @Valid @RequestBody MemberRole body) {
        organizations.updateRole(id, actor(), memberId, body.role());
        return ApiResponse.ok("Role updated", null);
    }

    @DeleteMapping("/{id}/members/{memberId}")
    public ApiResponse<?> removeMember(@PathVariable UUID id, @PathVariable long memberId) {
        organizations.removeMember(id, actor(), memberId);
        return ApiResponse.ok("Member removed", null);
    }

    @PutMapping("/{id}/monitors/{resourceId}")
    public ApiResponse<?> shareMonitor(@PathVariable UUID id, @PathVariable UUID resourceId) {
        organizations.shareMonitor(id, actor(), resourceId);
        return ApiResponse.ok("Monitor shared", null);
    }

    @DeleteMapping("/{id}/monitors/{resourceId}")
    public ApiResponse<?> unshareMonitor(@PathVariable UUID id, @PathVariable UUID resourceId) {
        organizations.unshareMonitor(id, actor(), resourceId);
        return ApiResponse.ok("Monitor removed from organization", null);
    }

    @GetMapping("/{id}/monitors/{resourceId}/history")
    public ApiResponse<?> monitorHistory(@PathVariable UUID id, @PathVariable UUID resourceId,
                                         @RequestParam Instant from, @RequestParam Instant to) {
        return ApiResponse.ok("", organizations.monitorHistory(id, resourceId, actor(), from, to));
    }

    private long actor() {
        return auth.getCurrentUser().orElseThrow().getId();
    }

    public record OrganizationName(@NotBlank @Size(max = 100) String name) {}
    public record NewMember(@NotBlank @Size(max = 150) String username, @NotNull OrganizationService.Role role) {}
    public record MemberRole(@NotNull OrganizationService.Role role) {}
}
