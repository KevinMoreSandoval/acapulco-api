package com.adarksolutions.acapulco_indications.dto.request;

import java.util.Set;
import java.util.UUID;
import jakarta.validation.constraints.*;

public record ManagedUserRequest(@NotBlank @Size(max = 255) String firstName,
        @NotBlank @Size(max = 255) String lastName, @NotBlank @Email @Size(max = 150) String email,
        String password, Boolean active,
        @NotNull @Size(max = 100) Set<@NotNull UUID> roleIds) {
    @Override public String toString() { return "ManagedUserRequest[REDACTED]"; }
}
