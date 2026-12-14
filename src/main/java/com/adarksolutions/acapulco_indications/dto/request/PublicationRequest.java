package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.NotNull;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;

public record PublicationRequest(@NotNull PublicationStatus status) {}
