package com.adarksolutions.acapulco_indications.dto.response;

import java.util.UUID;

public record LaboratoryAnalysisInterpretationResponse(Long id, UUID laboratoryAnalysisId, String interpretation, Integer displayOrder) {}
