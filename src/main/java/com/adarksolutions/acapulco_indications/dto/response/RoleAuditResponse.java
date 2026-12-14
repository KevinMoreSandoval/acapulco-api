package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import com.adarksolutions.acapulco_indications.security.Permission;

public record RoleAuditResponse(UUID id, String name, String description,
        Set<Permission> permissions, Instant createdAt) {}
