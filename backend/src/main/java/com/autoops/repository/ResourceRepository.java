package com.autoops.repository;

import com.autoops.constants.ResourceStatus;
import com.autoops.constants.ResourceType;
import com.autoops.entity.ResourceEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

@Repository
public interface ResourceRepository extends JpaRepository<ResourceEntity, UUID> {
    java.util.Optional<ResourceEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Page<ResourceEntity> findByUserId(Long userId, Pageable pageable);
    Page<ResourceEntity> findByResourceType(ResourceType type, Pageable pageable);
    Page<ResourceEntity> findByStatus(ResourceStatus status, Pageable pageable);
    @Query("select r from ResourceEntity r where (r.userId = ?1 or r.sponsorId = ?1) and r.status = ?2")
    Page<ResourceEntity> findSponsoredActive(Long userId, ResourceStatus status, Pageable pageable);
    List<ResourceEntity> findByUserId(Long userId);
    List<ResourceEntity> findByStatusOrderByCreatedAtAscIdAsc(ResourceStatus status);
    @Query("select r from ResourceEntity r where (r.userId = ?1 or r.sponsorId = ?1) and r.status = ?2")
    List<ResourceEntity> findSponsoredActive(Long userId, ResourceStatus status, Sort sort);
    @Query("select count(r) from ResourceEntity r where (r.userId = ?1 or r.sponsorId = ?1)")
    long countSponsored(Long userId);
    @Query("select count(r) from ResourceEntity r where (r.userId = ?1 or r.sponsorId = ?1) and r.status = ?2")
    long countSponsoredByStatus(Long userId, ResourceStatus status);
}

