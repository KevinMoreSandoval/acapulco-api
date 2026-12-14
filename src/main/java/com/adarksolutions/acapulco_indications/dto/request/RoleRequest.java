package com.adarksolutions.acapulco_indications.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RoleRequest(@NotBlank @Size(max = 20) String name, @NotBlank @Size(max = 200) String description) {}
