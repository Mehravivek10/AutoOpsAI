package com.autoops.repository;

import com.autoops.entity.WidgetEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface WidgetRepository extends JpaRepository<WidgetEntity, UUID> {
    List<WidgetEntity> findByDashboardId(UUID dashboardId);
}

