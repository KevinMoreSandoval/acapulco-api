package com.adarksolutions.acapulco_indications.dto.response;

import java.util.Set;
import java.util.UUID;
import com.adarksolutions.acapulco_indications.security.Permission;

public record RolePermissionsResponse(UUID roleId, Set<Permission> permissions) {}
