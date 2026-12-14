package com.adarksolutions.acapulco_indications.service;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.dto.request.RolePermissionsRequest;
import com.adarksolutions.acapulco_indications.dto.response.RolePermissionsResponse;
import com.adarksolutions.acapulco_indications.entity.Role;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;

@Service
@Transactional(readOnly = true)
public class RolePermissionService {
    private final RoleRepository roles;
    private final AuditRecorder audit;

    public RolePermissionService(RoleRepository roles, AuditRecorder audit) {
        this.roles = roles;
        this.audit = audit;
    }

    public RolePermissionsResponse get(UUID roleId) {
        Role role = require(roleId);
        return new RolePermissionsResponse(roleId, Set.copyOf(role.getPermissions()));
    }

    @Transactional
    public RolePermissionsResponse replace(UUID roleId, RolePermissionsRequest request) {
        Role role = require(roleId);
        if (role.getPermissions().equals(request.permissions())) {
            return new RolePermissionsResponse(roleId, Set.copyOf(role.getPermissions()));
        }
        String before = audit.snapshot(new RolePermissionsResponse(roleId, Set.copyOf(role.getPermissions())));
        role.setPermissions(new HashSet<>(request.permissions()));
        roles.saveAndFlush(role);
        var response = new RolePermissionsResponse(roleId, Set.copyOf(role.getPermissions()));
        audit.record(AuditAction.UPDATE_PERMISSIONS, "role-permissions", roleId, null, before, audit.snapshot(response));
        return response;
    }

    private Role require(UUID id) {
        return roles.findById(id).orElseThrow(() -> new ResourceNotFoundException("Rol", id));
    }
}
