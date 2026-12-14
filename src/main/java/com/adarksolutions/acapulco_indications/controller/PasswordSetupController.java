package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.adarksolutions.acapulco_indications.service.PasswordSetupService;

@RestController
public class PasswordSetupController {
    private final PasswordSetupService service;
    public PasswordSetupController(PasswordSetupService service) { this.service = service; }

    // Deliberately no Bean Validation on secret values: rejected values must not be logged.
    public record SetupRequest(
            @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY) String token,
            @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY) String password) {
        @Override public String toString() { return "SetupRequest[REDACTED]"; }
    }

    @PostMapping("/api/v1/auth/password-setup")
    public ResponseEntity<Void> complete(@RequestBody SetupRequest body, HttpServletRequest request) {
        service.complete(body.token(), body.password(), request.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/api/v1/user-management/{id}/invitation")
    public ResponseEntity<Void> resend(@PathVariable UUID id) {
        service.resend(id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
