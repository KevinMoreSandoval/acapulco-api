package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.response.UserRoleResponse;
import com.adarksolutions.acapulco_indications.service.UserRoleService;

@RestController
@RequestMapping("/api/v1/users/{userId}/roles")
public class UserRoleController {
    private final UserRoleService service;

    public UserRoleController(UserRoleService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserRoleResponse> list(@PathVariable UUID userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(userId, page, size);
    }

    @PutMapping("/{roleId}")
    public ResponseEntity<Void> assign(@PathVariable UUID userId,
            @PathVariable UUID roleId) {
        service.assign(userId, roleId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{roleId}")
    public ResponseEntity<Void> unassign(@PathVariable UUID userId,
            @PathVariable UUID roleId) {
        service.unassign(userId, roleId);
        return ResponseEntity.noContent().build();
    }
}
