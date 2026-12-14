package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.adarksolutions.acapulco_indications.dto.request.RolePermissionsRequest;
import com.adarksolutions.acapulco_indications.dto.response.RolePermissionsResponse;
import com.adarksolutions.acapulco_indications.service.RolePermissionService;

@RestController
@RequestMapping("/api/v1/roles/{roleId}/permissions")
public class RolePermissionController {
    private final RolePermissionService service;

    public RolePermissionController(RolePermissionService service) {
        this.service = service;
    }

    @GetMapping
    public RolePermissionsResponse get(@PathVariable UUID roleId) {
        return service.get(roleId);
    }

    @PutMapping
    public RolePermissionsResponse replace(@PathVariable UUID roleId,
            @Valid @RequestBody RolePermissionsRequest request) {
        return service.replace(roleId, request);
    }
}
