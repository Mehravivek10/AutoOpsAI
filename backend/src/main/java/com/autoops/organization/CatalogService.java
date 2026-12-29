package com.autoops.organization;

import com.autoops.constants.ResourceStatus;
import com.autoops.constants.ResourceType;
import com.autoops.entity.ResourceEntity;
import com.autoops.events.DashboardEvents;
import com.autoops.monitoring.MonitoringLimits;
import com.autoops.monitoring.MonitorSecrets;
import com.autoops.repository.ResourceRepository;
import com.autoops.repository.UserRepository;
import com.autoops.service.ResourceValidationService;
import com.autoops.service.TimeSeriesService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
class CatalogService {
    private final OrganizationService organizations;
    private final JdbcTemplate jdbc;
    private final ResourceRepository resources;
    private final UserRepository users;
    private final MonitoringLimits limits;
    private final MonitorSecrets secrets;
    private final ResourceValidationService validation;
    private final ApplicationEventPublisher events;
    private final TimeSeriesService history;

    CatalogService(OrganizationService organizations, JdbcTemplate jdbc, ResourceRepository resources,
                   UserRepository users, MonitoringLimits limits, ResourceValidationService validation,
                   ApplicationEventPublisher events, TimeSeriesService history, MonitorSecrets secrets) {
        this.secrets = secrets;
        this.organizations = organizations;
        this.jdbc = jdbc;
        this.resources = resources;
        this.users = users;
        this.limits = limits;
        this.validation = validation;
        this.events = events;
        this.history = history;
    }

    private void authorize(UUID org, long actor, boolean management) {
        var role = organizations.lockWorkspace(org, actor).role();
        if (role == OrganizationService.Role.VIEWER || management && role == OrganizationService.Role.ENGINEER) {
            throw new AccessDeniedException("Forbidden");
        }
    }

    private void insert(String sql, Object... args) {
        try {
            if (jdbc.update(sql, args) != 1) throw missing();
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That name is already in use here");
        }
    }

    public UUID project(UUID org, long actor, String name) {
        authorize(org, actor, true);
        UUID id = UUID.randomUUID();
        insert("INSERT INTO projects (id, organization_id, name) VALUES (?, ?, ?)", id, org, name.strip());
        return id;
    }

    public UUID environment(UUID org, long actor, UUID project, String name) {
        authorize(org, actor, true);
        UUID id = UUID.randomUUID();
        insert("""
                INSERT INTO environments (id, organization_id, project_id, name)
                SELECT ?, organization_id, id, ? FROM projects WHERE organization_id = ? AND id = ?
                """, id, name.strip(), org, project);
        return id;
    }

    public UUID service(UUID org, long actor, UUID environment, Catalog.ServiceInput body) {
        authorize(org, actor, false);
        UUID id = UUID.randomUUID();
        insert("""
                INSERT INTO catalog_services (id, organization_id, environment_id, name, service_type,
                    owning_team, criticality, description, tags, runbook)
                SELECT ?, organization_id, id, ?, ?, ?, ?, ?, ?, ? FROM environments WHERE organization_id = ? AND id = ?
                """, id, body.name().strip(), body.type().name(), body.team().strip(), body.criticality().name(),
                body.description(), body.tags(), body.runbook(), org, environment);
        return id;
    }

    private long lockSponsor(UUID org) {
        long sponsor = jdbc.queryForObject("""
                SELECT user_id FROM organization_memberships WHERE organization_id = ? AND role = 'OWNER'
                """, Long.class, org);
        users.lockById(sponsor).filter(user -> user.isEnabled()).orElseThrow(() -> new AccessDeniedException("Forbidden"));
        return sponsor;
    }

    private void checkCapacity(long sponsor, boolean creating) {
        var plan = limits.forUser(sponsor);
        if ((creating && resources.countSponsored(sponsor) >= plan.maxResources())
                || resources.countSponsoredByStatus(sponsor, ResourceStatus.ACTIVE) >= plan.maxActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Organization owner's monitoring limit reached");
        }
    }

    public UUID monitor(UUID org, long actor, UUID service, Catalog.MonitorInput body) {
        authorize(org, actor, false);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_services WHERE organization_id = ? AND id = ?",
                Long.class, org, service) != 1) throw missing();
        limits.validateInterval(body.interval());
        validation.validateCreate(body.type(), body.url());
        long sponsor = lockSponsor(org);
        checkCapacity(sponsor, true);
        var resource = new ResourceEntity();
        resource.assignService(org, service, sponsor);
        resource.setResourceName(body.name().strip());
        resource.setResourceType(body.type());
        resource.setResourceUrl(body.url());
        resource.setMonitoringFrequency(body.interval());
        resource.setStatus(ResourceStatus.ACTIVE);
        resource.setCreatedBy(Long.toString(actor));
        if (body.bearerToken() != null && !body.bearerToken().isEmpty()) {
            if (!body.url().startsWith("https://")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"HTTPS required for bearer checks");
            byte[] sealed = secrets.seal(resource.getId(),body.url(),body.bearerToken());
            resources.saveAndFlush(resource);
            if (jdbc.update("UPDATE monitor_jobs SET credential=? WHERE resource_id=? AND organization_id=?",
                    sealed,resource.getId(),org)!=1) throw new IllegalStateException("Missing job");
        } else resources.save(resource);
        events.publishEvent(new DashboardEvents.MonitoringChanged(sponsor, null));
        return resource.getId();
    }

    public void setActive(UUID org, long actor, UUID id, boolean active) {
        authorize(org, actor, false);
        long sponsor = lockSponsor(org);
        var resource = resources.findByIdAndOrganizationId(id, org).orElseThrow(CatalogService::missing);
        var status = active ? ResourceStatus.ACTIVE : ResourceStatus.INACTIVE;
        if (resource.getStatus() == status) return;
        if (active) {
            validation.validateCreate(resource.getResourceType(), resource.getResourceUrl());
            checkCapacity(sponsor, false);
        }
        resource.setStatus(status);
        resource.setUpdatedBy(Long.toString(actor));
        events.publishEvent(new DashboardEvents.MonitoringChanged(sponsor, null));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TimeSeriesService.Series latency(UUID org, long actor, UUID id, Instant from, Instant to) {
        organizations.requireAccess(org, actor);
        var resource = resources.findByIdAndOrganizationId(id, org).orElseThrow(CatalogService::missing);
        String metric = resource.getResourceType() == ResourceType.WEBSITE ? "LATENCY" : "RESPONSE_TIME";
        return history.resource(id, metric, from, to);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Catalog item not found");
    }
}
