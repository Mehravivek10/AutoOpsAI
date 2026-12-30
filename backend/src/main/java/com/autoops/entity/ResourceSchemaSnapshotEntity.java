package com.autoops.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resource_schema_snapshots")
public class ResourceSchemaSnapshotEntity {
    @Id
    @Column(name = "resource_id", columnDefinition = "uuid")
    private UUID resourceId;

    @Column(nullable = false, length = 64)
    private String signature;

    @Column(nullable = false, columnDefinition = "text")
    private String fields;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID resourceId) { this.resourceId = resourceId; }
    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
    public String getFields() { return fields; }
    public void setFields(String fields) { this.fields = fields; }
    public Instant getObservedAt() { return observedAt; }
    public void setObservedAt(Instant observedAt) { this.observedAt = observedAt; }
}
