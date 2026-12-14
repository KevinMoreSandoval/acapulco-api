package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record LaboratoryAnalysisRequest(@NotBlank @Size(max = 255) String name, @Size(max = 255) String description,
            @NotNull @Positive Long analysisTypeId,
            @Size(max = 50) List<@NotNull @Positive Long> sampleTypeIds) {}
