package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import com.adarksolutions.acapulco_indications.audit.AuditAction;

public record AuditLogResponse(Long id, Instant occurredAt, UUID actorId, String actorEmail,
        Set<String> actorRoles, AuditAction action, String resource, String resourceId, UUID analysisId,
        boolean credentialsChanged,
        JsonNode beforeValues, JsonNode afterValues, String requestMethod, String requestPath) {}
