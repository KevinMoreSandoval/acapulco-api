package com.adarksolutions.acapulco_indications.dto.request;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record AnalysisViewRequest(@NotNull UUID visitorId) {}
