package com.adarksolutions.acapulco_indications.dto.response;

import java.util.List;

public record DashboardStatisticsResponse(long totalTests, long publishedTests, long draftTests,
        long activeUsers, long visitsLast30Days, List<CategoryTestCountResponse> testsByCategory,
        List<MostViewedAnalysisResponse> mostViewed) {}
