package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.ManagedUserRequest;
import com.adarksolutions.acapulco_indications.dto.response.ManagedUserResponse;
import com.adarksolutions.acapulco_indications.service.ManagedUserService;

@RestController
@RequestMapping("/api/v1/user-management")
public class ManagedUserController {
    private final ManagedUserService service;
    public ManagedUserController(ManagedUserService service) { this.service = service; }
    @GetMapping
    public ResponseEntity<PageResponse<ManagedUserResponse>> list(@RequestParam(defaultValue = "") @Size(max = 150) String search,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) UUID roleId,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(search, active, roleId, page, size));
    }
    @PostMapping
    public ResponseEntity<ManagedUserResponse> create(@Valid @RequestBody ManagedUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(request));
    }
    @PutMapping("/{id}")
    public ResponseEntity<ManagedUserResponse> update(@PathVariable UUID id, @Valid @RequestBody ManagedUserRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.update(id, request));
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
