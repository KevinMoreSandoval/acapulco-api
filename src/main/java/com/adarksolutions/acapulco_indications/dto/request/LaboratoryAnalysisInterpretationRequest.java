package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record LaboratoryAnalysisInterpretationRequest(@NotBlank @Size(max = 250) String interpretation,
            @NotNull @PositiveOrZero Integer displayOrder) {}
