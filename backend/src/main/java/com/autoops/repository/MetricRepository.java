package com.autoops.repository;

import com.autoops.entity.MetricEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MetricRepository extends JpaRepository<MetricEntity, UUID> {
    List<MetricEntity> findByResourceId(UUID resourceId);
    List<MetricEntity> findByDashboardId(UUID dashboardId);
    List<MetricEntity> findTop100ByResourceIdOrderByCreatedAtDesc(UUID resourceId);
    Optional<MetricEntity> findFirstByResourceIdAndMetricTypeAndMetricValueOrderByCreatedAtDesc(
            UUID resourceId, String metricType, Double metricValue);
    List<MetricEntity> findByResourceIdAndMetricTypeOrderByCreatedAtDescIdDesc(
            UUID resourceId, String metricType, Pageable pageable);
    long countByResourceId(UUID resourceId);
}
