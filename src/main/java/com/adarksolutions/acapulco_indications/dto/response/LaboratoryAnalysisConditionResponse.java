package com.adarksolutions.acapulco_indications.dto.response;

import java.util.UUID;

public record LaboratoryAnalysisConditionResponse(Long id, UUID laboratoryAnalysisId, String condition, Integer displayOrder) {}
