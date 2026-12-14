package com.adarksolutions.acapulco_indications.dto.response;

import java.util.UUID;

public record MostViewedAnalysisResponse(UUID analysisId, String name, long visits, long uniqueVisitors) {}
