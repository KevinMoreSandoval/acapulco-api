package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record UserProfileResponse(UUID userId, String firstName, String lastName, String documentType,
            String documentNumber, String phoneNumber, LocalDate birthDate,
            String profileImageUrl, Instant createdAt, Instant updatedAt) {}
