package com.adarksolutions.acapulco_indications.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.adarksolutions.acapulco_indications.dto.response.DashboardStatisticsResponse;
import com.adarksolutions.acapulco_indications.service.DashboardStatisticsService;

@RestController
public class DashboardStatisticsController {
    private final DashboardStatisticsService service;

    public DashboardStatisticsController(DashboardStatisticsService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/statistics/dashboard")
    public ResponseEntity<DashboardStatisticsResponse> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get());
    }
}
