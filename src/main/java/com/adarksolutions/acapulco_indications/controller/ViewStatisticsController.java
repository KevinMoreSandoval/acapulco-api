package com.adarksolutions.acapulco_indications.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import com.adarksolutions.acapulco_indications.dto.response.ViewStatisticsResponse;
import com.adarksolutions.acapulco_indications.dto.response.PublicAnalysisPopularityResponse;
import com.adarksolutions.acapulco_indications.service.ViewStatisticsService;

@RestController
@RequestMapping("/api/v1/statistics/views")
public class ViewStatisticsController {
    private final ViewStatisticsService service;

    public ViewStatisticsController(ViewStatisticsService service) {
        this.service = service;
    }

    @GetMapping
    public ViewStatisticsResponse get(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID analysisId,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return service.get(from, to, analysisId, limit);
    }

    @GetMapping("/public-ranking")
    public List<PublicAnalysisPopularityResponse> getPublicRanking() {
        return service.publicRanking();
    }
}
