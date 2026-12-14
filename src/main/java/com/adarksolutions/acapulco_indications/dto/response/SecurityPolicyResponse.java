package com.adarksolutions.acapulco_indications.dto.response;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.adarksolutions.acapulco_indications.security.Permission;

public record SecurityPolicyResponse(Map<String, Set<Permission>> permissions,
        Map<String, Set<UUID>> members) {}
