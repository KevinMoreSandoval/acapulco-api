package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalysisTypeRequest(@NotBlank @Size(max = 255) String name, @Size(max = 255) String description) {}
