package com.adarksolutions.acapulco_indications.controller;

import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.adarksolutions.acapulco_indications.dto.response.PermissionResponse;
import com.adarksolutions.acapulco_indications.security.Permission;

@RestController
public class PermissionController {
    @GetMapping("/api/v1/permissions")
    public List<PermissionResponse> list() {
        return Arrays.stream(Permission.values())
                .map(permission -> new PermissionResponse(permission.name(), permission.getDescription()))
                .toList();
    }
}
