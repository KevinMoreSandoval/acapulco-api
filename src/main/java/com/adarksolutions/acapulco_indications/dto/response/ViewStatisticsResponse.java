package com.adarksolutions.acapulco_indications.dto.response;

import java.time.LocalDate;
import java.util.List;

public record ViewStatisticsResponse(LocalDate from, LocalDate to, String timezone,
        long visits, long uniqueVisitors, List<MostViewedAnalysisResponse> mostViewed) {}
