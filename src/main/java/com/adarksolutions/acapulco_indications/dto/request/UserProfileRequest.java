package com.adarksolutions.acapulco_indications.dto.request;

import java.time.LocalDate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

public record UserProfileRequest(@NotBlank @Size(max = 255) String firstName,
            @NotBlank @Size(max = 255) String lastName,
            @Size(max = 255) String documentType, @Size(max = 255) String documentNumber,
            @Size(max = 255) String phoneNumber, @PastOrPresent LocalDate birthDate,
            @Size(max = 255) String profileImageUrl) {}
