package com.autoops.organization;

import com.autoops.service.TimeSeriesService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OrganizationService {
    public enum Role {
        OWNER, ADMIN, ENGINEER, VIEWER;

        boolean manages(Role target) {
            return target != OWNER && (this == OWNER || this == ADMIN && target != ADMIN);
        }
    }

    private final JdbcTemplate jdbc;
    private final TimeSeriesService history;

    private final Catalog catalog;

    public OrganizationService(JdbcTemplate jdbc, TimeSeriesService history, Catalog catalog) {
        this.catalog = catalog;
        this.jdbc = jdbc;
        this.history = history;
    }

    @Transactional
    public void createPersonal(long userId) {
        create("Personal workspace", userId, userId);
    }

    @Transactional
    public Organization createTeam(String name, long userId) {
        return create(name.strip(), userId, null);
    }

    private Organization create(String name, long userId, Long personalOwner) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO organizations (id, name, personal_owner_id) VALUES (?, ?, ?)", id, name, personalOwner);
        jdbc.update("INSERT INTO organization_memberships (organization_id, user_id, role) VALUES (?, ?, 'OWNER')",
                id, userId);
        return new Organization(id, name, personalOwner != null, Role.OWNER);
    }

    public List<Organization> list(long actorId) {
        return jdbc.query("""
                SELECT o.id, o.name, o.personal_owner_id, m.role
                FROM organization_memberships m JOIN organizations o ON o.id = m.organization_id
                WHERE m.user_id = ? ORDER BY o.personal_owner_id NULLS LAST, o.name, o.id
                """, (row, index) -> new Organization(row.getObject("id", UUID.class), row.getString("name"),
                row.getObject("personal_owner_id") != null, Role.valueOf(row.getString("role"))), actorId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Workspace workspace(UUID id, long actorId) {
        var access = requireAccess(id, actorId);
        var members = jdbc.query("""
                SELECT u.id, u.username, m.role
                FROM organization_memberships m JOIN users u ON u.id = m.user_id
                WHERE m.organization_id = ? ORDER BY u.username, u.id
                """, (row, index) -> new Member(row.getLong("id"), row.getString("username"),
                Role.valueOf(row.getString("role"))), id);
        var monitors = jdbc.query("""
                SELECT r.id, r.resource_name, r.resource_type, r.status, r.user_id, recent.created_at, recent.metric_value
                FROM resources r
                LEFT JOIN organization_monitors om ON om.resource_id = r.id AND om.organization_id = ?
                LEFT JOIN metrics recent ON recent.id = (
                    SELECT m.id FROM metrics m WHERE m.resource_id = r.id AND m.metric_type = 'AVAILABILITY'
                    ORDER BY m.created_at DESC, m.id DESC LIMIT 1
                )
                WHERE r.user_id = ? OR om.resource_id IS NOT NULL
                ORDER BY r.resource_name, r.id
                """, (row, index) -> {
            var checked = row.getObject("created_at", java.time.OffsetDateTime.class);
            return new Monitor(row.getObject("id", UUID.class), row.getString("resource_name"),
                    row.getString("resource_type"), row.getString("status"),
                    row.getLong("user_id") == actorId, checked == null ? null : checked.toInstant(),
                    row.getObject("metric_value", Double.class));
        }, id, access.personalOwner());
        return new Workspace(access.organization(id), members, monitors, catalog.read(id, access.role() != Role.VIEWER));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TimeSeriesService.Series monitorHistory(UUID id, UUID resourceId, long actorId, Instant from, Instant to) {
        var access = requireAccess(id, actorId);
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM resources r WHERE r.id = ? AND (
                        r.user_id = ? OR r.organization_id = ? OR EXISTS (
                            SELECT 1 FROM organization_monitors om WHERE om.organization_id = ? AND om.resource_id = r.id
                        )
                    )
                )
                """, Boolean.class, resourceId, access.personalOwner(), id, id))) {
            throw notFound("Monitor not found");
        }
        return history.resource(resourceId, "AVAILABILITY", from, to);
    }

    @Transactional
    public void rename(UUID id, long actorId, String name) {
        var access = lockTeam(id, actorId);
        if (!access.role().manages(Role.ENGINEER)) throw new AccessDeniedException("Forbidden");
        jdbc.update("UPDATE organizations SET name = ? WHERE id = ?", name.strip(), id);
    }

    @Transactional
    public void addMember(UUID id, long actorId, String username, Role role) {
        var access = lockTeam(id, actorId);
        if (!access.role().manages(role)) throw new AccessDeniedException("Forbidden");
        long memberId = jdbc.query("SELECT id FROM users WHERE username = ? AND enabled = true",
                (row, index) -> row.getLong(1), username).stream().findFirst()
                .orElseThrow(() -> notFound("Account not found"));
        if (memberRole(id, memberId) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account is already a member");
        }
        jdbc.update("INSERT INTO organization_memberships (organization_id, user_id, role) VALUES (?, ?, ?)",
                id, memberId, role.name());
    }

    @Transactional
    public void updateRole(UUID id, long actorId, long memberId, Role role) {
        var access = lockTeam(id, actorId);
        requireManages(access, id, memberId);
        if (!access.role().manages(role)) throw new AccessDeniedException("Forbidden");
        jdbc.update("UPDATE organization_memberships SET role = ? WHERE organization_id = ? AND user_id = ?",
                role.name(), id, memberId);
    }

    @Transactional
    public void removeMember(UUID id, long actorId, long memberId) {
        var access = lockTeam(id, actorId);
        requireManages(access, id, memberId);
        jdbc.update("""
                DELETE FROM organization_monitors WHERE organization_id = ?
                AND resource_id IN (SELECT id FROM resources WHERE user_id = ?)
                """, id, memberId);
        jdbc.update("DELETE FROM organization_memberships WHERE organization_id = ? AND user_id = ?", id, memberId);
    }

    @Transactional
    public void shareMonitor(UUID id, long actorId, UUID resourceId) {
        var access = lockTeam(id, actorId);
        if (access.role() == Role.VIEWER) throw new AccessDeniedException("Forbidden");
        // Lock the resource until the link is inserted so an overlapping delete cannot leave a stale share.
        if (jdbc.query("SELECT id FROM resources WHERE id = ? AND user_id = ? FOR UPDATE",
                (row, index) -> row.getObject(1, UUID.class), resourceId, actorId).isEmpty()) {
            throw notFound("Monitor not found");
        }
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM organization_monitors WHERE organization_id = ? AND resource_id = ?)
                """, Boolean.class, id, resourceId))) {
            jdbc.update("INSERT INTO organization_monitors (organization_id, resource_id) VALUES (?, ?)", id, resourceId);
        }
    }

    @Transactional
    public void unshareMonitor(UUID id, long actorId, UUID resourceId) {
        var access = lockTeam(id, actorId);
        if (access.role() == Role.VIEWER) throw new AccessDeniedException("Forbidden");
        var owners = jdbc.query("""
                SELECT r.user_id FROM organization_monitors om JOIN resources r ON r.id = om.resource_id
                WHERE om.organization_id = ? AND om.resource_id = ?
                """, (row, index) -> row.getLong(1), id, resourceId);
        if (owners.isEmpty()) throw notFound("Monitor not found");
        if (access.role() == Role.ENGINEER && owners.getFirst() != actorId) {
            throw new AccessDeniedException("Forbidden");
        }
        jdbc.update("DELETE FROM organization_monitors WHERE organization_id = ? AND resource_id = ?", id, resourceId);
    }

    private void requireManages(Access access, UUID id, long memberId) {
        // Reject viewers and engineers before looking up the target member.
        if (!access.role().manages(Role.ENGINEER)) throw new AccessDeniedException("Forbidden");
        Role assigned = memberRole(id, memberId);
        if (assigned == null) throw notFound("Member not found");
        if (!access.role().manages(assigned)) throw new AccessDeniedException("Forbidden");
    }

    private Role memberRole(UUID id, long memberId) {
        return jdbc.query("SELECT role FROM organization_memberships WHERE organization_id = ? AND user_id = ?",
                (row, index) -> Role.valueOf(row.getString(1)), id, memberId).stream().findFirst().orElse(null);
    }

    private Access lockTeam(UUID id, long actorId) {
        var access = lockWorkspace(id, actorId);
        if (access.personalOwner() != null) throw new AccessDeniedException("Personal workspaces are private");
        return access;
    }

    Access lockWorkspace(UUID id, long actorId) {
        // Check before taking a lock, then recheck after locking against concurrent membership changes.
        requireAccess(id, actorId);
        jdbc.query("SELECT id FROM organizations WHERE id = ? FOR UPDATE",
                (row, index) -> row.getObject(1, UUID.class), id);
        return requireAccess(id, actorId);
    }

    Access requireAccess(UUID id, long actorId) {
        return jdbc.query("""
                SELECT o.name, o.personal_owner_id, m.role
                FROM organization_memberships m JOIN organizations o ON o.id = m.organization_id
                WHERE m.organization_id = ? AND m.user_id = ?
                """, (row, index) -> new Access(row.getString("name"), row.getObject("personal_owner_id", Long.class),
                Role.valueOf(row.getString("role"))), id, actorId).stream().findFirst()
                .orElseThrow(() -> notFound("Organization not found"));
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    record Access(String name, Long personalOwner, Role role) {
        Organization organization(UUID id) {
            return new Organization(id, name, personalOwner != null, role);
        }
    }

    public record Organization(UUID id, String name, boolean personal, Role role) {}
    public record Member(long id, String username, Role role) {}
    public record Monitor(UUID id, String name, String type, String status, boolean owned, Instant checked, Double availability) {}
    public record Workspace(Organization organization, List<Member> members, List<Monitor> monitors, Catalog.Snapshot catalog) {}
}
