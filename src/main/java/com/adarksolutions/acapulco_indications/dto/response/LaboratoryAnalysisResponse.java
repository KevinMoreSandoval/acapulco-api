package com.adarksolutions.acapulco_indications.dto.response;

import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LaboratoryAnalysisResponse(UUID id, String name, String description,
        Long analysisTypeId, PublicationStatus status, Instant createdAt, List<Long> sampleTypeIds, Instant archivedAt) {}
