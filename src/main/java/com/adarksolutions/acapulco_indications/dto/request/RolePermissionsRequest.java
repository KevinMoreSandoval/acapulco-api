package com.adarksolutions.acapulco_indications.dto.request;

import java.util.Set;
import jakarta.validation.constraints.NotNull;
import com.adarksolutions.acapulco_indications.security.Permission;

public record RolePermissionsRequest(@NotNull Set<@NotNull Permission> permissions) {}
