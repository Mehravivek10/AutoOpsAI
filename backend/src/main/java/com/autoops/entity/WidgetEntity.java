package com.autoops.entity;

import com.autoops.constants.WidgetType;
import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "widgets")
@EntityListeners(AuditingEntityListener.class)
public class WidgetEntity {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id = UUID.randomUUID();

    @Column(name = "dashboard_id", nullable = false, columnDefinition = "uuid")
    private UUID dashboardId;

    @Column(name = "widget_name", nullable = false)
    private String widgetName;

    @Enumerated(EnumType.STRING)
    @Column(name = "widget_type", nullable = false)
    private WidgetType widgetType;

    @Column(name = "widget_position")
    private Integer widgetPosition = 0;

    @Column(name = "widget_configuration_json", columnDefinition = "text")
    private String widgetConfigurationJson;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    // getters and setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getDashboardId() { return dashboardId; }
    public void setDashboardId(UUID dashboardId) { this.dashboardId = dashboardId; }

    public String getWidgetName() { return widgetName; }
    public void setWidgetName(String widgetName) { this.widgetName = widgetName; }

    public WidgetType getWidgetType() { return widgetType; }
    public void setWidgetType(WidgetType widgetType) { this.widgetType = widgetType; }

    public Integer getWidgetPosition() { return widgetPosition; }
    public void setWidgetPosition(Integer widgetPosition) { this.widgetPosition = widgetPosition; }

    public String getWidgetConfigurationJson() { return widgetConfigurationJson; }
    public void setWidgetConfigurationJson(String widgetConfigurationJson) { this.widgetConfigurationJson = widgetConfigurationJson; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}

