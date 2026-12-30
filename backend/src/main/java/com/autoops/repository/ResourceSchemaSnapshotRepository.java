package com.autoops.repository;

import com.autoops.entity.ResourceSchemaSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ResourceSchemaSnapshotRepository extends JpaRepository<ResourceSchemaSnapshotEntity, UUID> {
}
