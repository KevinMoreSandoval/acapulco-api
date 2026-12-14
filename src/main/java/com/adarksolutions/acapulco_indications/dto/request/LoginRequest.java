package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

public record LoginRequest(
        @NotBlank @Email @Size(max = 150) String email,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 1024) String password) {
    @Override
    public String toString() {
        return "LoginRequest[REDACTED]";
    }
}
