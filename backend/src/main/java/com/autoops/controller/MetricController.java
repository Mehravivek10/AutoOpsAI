package com.autoops.controller;

import com.autoops.constants.ApiPaths;
import com.autoops.entity.MetricEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.dto.ResourceQualityDTO;
import com.autoops.exception.ValidationException;
import com.autoops.repository.MetricRepository;
import com.autoops.repository.ResourceRepository;
import com.autoops.security.AuthUtil;
import com.autoops.service.DataQualityService;
import com.autoops.service.TimeSeriesService;
import com.autoops.web.ApiResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.METRICS)
public class MetricController {

    private final MetricRepository metricRepository;
    private final ResourceRepository resourceRepository;
    private final AuthUtil authUtil;
    private final DataQualityService dataQualityService;
    private final TimeSeriesService timeSeries;

    public MetricController(
            MetricRepository metricRepository,
            ResourceRepository resourceRepository,
            AuthUtil authUtil,
            DataQualityService dataQualityService, TimeSeriesService timeSeries) {
        this.metricRepository = metricRepository;
        this.resourceRepository = resourceRepository;
        this.authUtil = authUtil;
        this.dataQualityService = dataQualityService;
        this.timeSeries = timeSeries;
    }

    @GetMapping("/resource/{resourceId}")
    public ResponseEntity<ApiResponse<List<MetricEntity>>> forResource(@PathVariable UUID resourceId) {
        ResourceEntity resource = getOwnedResource(resourceId);
        return ResponseEntity.ok(ApiResponse.ok("", metricRepository.findTop100ByResourceIdOrderByCreatedAtDesc(resource.getId())));
    }

    @GetMapping("/resource/{resourceId}/series")
    public ResponseEntity<ApiResponse<List<MetricEntity>>> series(
            @PathVariable UUID resourceId,
            @RequestParam String metricType,
            @RequestParam(defaultValue = "30") int limit) {
        ResourceEntity resource = getOwnedResource(resourceId);
        if (!metricType.matches("[A-Z0-9_]{1,100}") || limit < 1 || limit > 120) {
            throw new ValidationException("Use a supported metric type and a sample limit from 1 to 120");
        }
        var samples = metricRepository.findByResourceIdAndMetricTypeOrderByCreatedAtDescIdDesc(
                resource.getId(), metricType, PageRequest.of(0, limit));
        return ResponseEntity.ok(ApiResponse.ok("", samples));
    }

    @GetMapping("/resource/{resourceId}/history")
    public ApiResponse<TimeSeriesService.Series> history(@PathVariable UUID resourceId,
            @RequestParam String metricType, @RequestParam Instant from, @RequestParam Instant to) {
        var resource = getOwnedResource(resourceId);
        return ApiResponse.ok("", timeSeries.resource(resource.getId(), metricType, from, to));
    }

    @GetMapping("/resource/{resourceId}/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> summary(@PathVariable UUID resourceId) {
        ResourceEntity resource = getOwnedResource(resourceId);
        List<MetricEntity> metrics = metricRepository.findTop100ByResourceIdOrderByCreatedAtDesc(resource.getId());

        Map<String, Double> latest = new LinkedHashMap<>();
        for (MetricEntity metric : metrics) {
            latest.putIfAbsent(metric.getMetricType(), metric.getMetricValue());
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resourceId", resource.getId());
        response.put("metricCount", metricRepository.countByResourceId(resource.getId()));
        response.put("latest", latest);
        return ResponseEntity.ok(ApiResponse.ok("", response));
    }

    @GetMapping("/resource/{resourceId}/quality")
    public ResponseEntity<ApiResponse<ResourceQualityDTO>> quality(@PathVariable UUID resourceId) {
        ResourceEntity resource = getOwnedResource(resourceId);
        return ResponseEntity.ok(ApiResponse.ok("", dataQualityService.getResourceQuality(resource, java.time.Instant.now())));
    }

    private ResourceEntity getOwnedResource(UUID resourceId) {
        var user = authUtil.getCurrentUser().orElseThrow();
        ResourceEntity resource = resourceRepository.findById(resourceId)
                .orElseThrow(() -> new com.autoops.exception.ResourceNotFoundException("Resource not found"));
        if (!resource.getUserId().equals(user.getId())) {
            throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        }
        return resource;
    }
}
