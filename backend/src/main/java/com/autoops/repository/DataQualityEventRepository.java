package com.autoops.repository;

import com.autoops.entity.DataQualityEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DataQualityEventRepository extends JpaRepository<DataQualityEventEntity, UUID> {
    List<DataQualityEventEntity> findTop20ByResourceIdAndEventTypeOrderByObservedAtDesc(UUID resourceId, String eventType);
}
