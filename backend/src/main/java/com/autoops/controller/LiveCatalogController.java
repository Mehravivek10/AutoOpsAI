package com.autoops.controller;

import com.autoops.monitoring.LiveCatalog;
import com.autoops.service.TimeSeriesService;
import com.autoops.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/catalog")
public class LiveCatalogController {
    private final LiveCatalog catalog;

    public LiveCatalogController(LiveCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public ApiResponse<List<LiveCatalog.FeedView>> feeds() {
        return ApiResponse.ok("", catalog.feeds());
    }

    @GetMapping("/{feedId}/series")
    public ApiResponse<TimeSeriesService.Series> history(@PathVariable String feedId,
            @RequestParam String metric, @RequestParam Instant from, @RequestParam Instant to) {
        return ApiResponse.ok("", catalog.range(feedId, metric, from, to));
    }
}
