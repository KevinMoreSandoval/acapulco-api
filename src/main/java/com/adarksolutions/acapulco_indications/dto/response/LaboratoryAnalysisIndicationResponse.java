package com.adarksolutions.acapulco_indications.dto.response;

import java.util.UUID;

public record LaboratoryAnalysisIndicationResponse(Long id, UUID laboratoryAnalysisId, String indication, Integer displayOrder) {}
