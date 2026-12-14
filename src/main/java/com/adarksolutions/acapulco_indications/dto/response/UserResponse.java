package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, boolean active, Instant createdAt, Instant updatedAt) {}
