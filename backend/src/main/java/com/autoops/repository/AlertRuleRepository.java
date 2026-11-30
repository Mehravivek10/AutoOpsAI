package com.autoops.repository;

import com.autoops.entity.AlertRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface AlertRuleRepository extends JpaRepository<AlertRuleEntity, UUID> {
  List<AlertRuleEntity> findByUserIdAndEnabledTrue(Long userId);
  List<AlertRuleEntity> findByResourceIdAndEnabledTrue(UUID resourceId);
}

