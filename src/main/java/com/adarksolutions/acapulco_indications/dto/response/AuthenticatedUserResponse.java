package com.adarksolutions.acapulco_indications.dto.response;

import java.util.Set;
import com.adarksolutions.acapulco_indications.security.Permission;

public record AuthenticatedUserResponse(String email, Set<String> roles, Set<Permission> permissions,
        String firstName, String lastName, String profileImageUrl) {}
