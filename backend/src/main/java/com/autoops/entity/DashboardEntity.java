package com.autoops.entity;

import com.autoops.constants.DashboardStatus;
import com.autoops.constants.DashboardType;
import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dashboards")
@EntityListeners(AuditingEntityListener.class)
public class DashboardEntity {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id = UUID.randomUUID();

    @Column(name = "resource_id", nullable = false, columnDefinition = "uuid")
    private UUID resourceId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "dashboard_name", nullable = false)
    private String dashboardName;

    @Enumerated(EnumType.STRING)
    @Column(name = "dashboard_type", nullable = false)
    private DashboardType dashboardType;

    @Enumerated(EnumType.STRING)
    private DashboardStatus status = DashboardStatus.CREATING;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    // getters and setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID resourceId) { this.resourceId = resourceId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getDashboardName() { return dashboardName; }
    public void setDashboardName(String dashboardName) { this.dashboardName = dashboardName; }

    public DashboardType getDashboardType() { return dashboardType; }
    public void setDashboardType(DashboardType dashboardType) { this.dashboardType = dashboardType; }

    public DashboardStatus getStatus() { return status; }
    public void setStatus(DashboardStatus status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}

