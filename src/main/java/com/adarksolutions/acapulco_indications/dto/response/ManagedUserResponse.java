package com.adarksolutions.acapulco_indications.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ManagedUserResponse(UUID id, String firstName, String lastName, String email,
        boolean active, Instant createdAt, List<AssignedRole> roles, boolean invitationPending) {
    public record AssignedRole(UUID id, String name) {}
}
