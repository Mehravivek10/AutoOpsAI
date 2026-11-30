package com.autoops.repository;

import com.autoops.entity.DashboardEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DashboardRepository extends JpaRepository<DashboardEntity, UUID> {
    Page<DashboardEntity> findByUserId(Long userId, Pageable pageable);
    List<DashboardEntity> findByResourceId(UUID resourceId);
    List<DashboardEntity> findByResourceIdAndUserId(UUID resourceId, Long userId);
}