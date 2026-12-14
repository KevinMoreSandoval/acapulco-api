package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import com.adarksolutions.acapulco_indications.dto.request.UserProfileRequest;
import com.adarksolutions.acapulco_indications.dto.response.UserProfileResponse;
import com.adarksolutions.acapulco_indications.service.UserProfileService;

@RestController
@RequestMapping("/api/v1/users/{userId}/profile")
public class UserProfileController {
    private final UserProfileService service;

    public UserProfileController(UserProfileService service) {
        this.service = service;
    }

    @GetMapping
    public UserProfileResponse get(@PathVariable UUID userId) {
        return service.get(userId);
    }

    @PostMapping
    public ResponseEntity<UserProfileResponse> create(@PathVariable UUID userId,
            @Valid @RequestBody UserProfileRequest request) {
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().build().toUri())
                .body(service.create(userId, request));
    }

    @PutMapping
    public UserProfileResponse update(@PathVariable UUID userId, @Valid @RequestBody UserProfileRequest request) {
        return service.update(userId, request);
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(@PathVariable UUID userId) {
        service.delete(userId);
        return ResponseEntity.noContent().build();
    }
}
