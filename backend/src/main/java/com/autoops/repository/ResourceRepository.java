package com.autoops.repository;

import com.autoops.constants.ResourceStatus;
import com.autoops.constants.ResourceType;
import com.autoops.entity.ResourceEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ResourceRepository extends JpaRepository<ResourceEntity, UUID> {
	Page<ResourceEntity> findByUserId(Long userId, Pageable pageable);
	Page<ResourceEntity> findByResourceType(ResourceType type, Pageable pageable);
	Page<ResourceEntity> findByStatus(ResourceStatus status, Pageable pageable);
	Page<ResourceEntity> findByUserIdAndStatus(Long userId, ResourceStatus status, Pageable pageable);
	List<ResourceEntity> findByUserId(Long userId);
    List<ResourceEntity> findByStatusOrderByCreatedAtAscIdAsc(ResourceStatus status);
    List<ResourceEntity> findByUserIdAndStatus(Long userId, ResourceStatus status, Sort sort);
    long countByUserId(Long userId);
    long countByUserIdAndStatus(Long userId, ResourceStatus status);
}

