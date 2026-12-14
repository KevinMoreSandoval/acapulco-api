package com.adarksolutions.acapulco_indications.controller;

import java.net.URI;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisRequest;
import com.adarksolutions.acapulco_indications.dto.request.PublicationRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisResponse;
import com.adarksolutions.acapulco_indications.service.LaboratoryAnalysisService;

@RestController
@RequestMapping("/api/v1/laboratory-analyses")
public class LaboratoryAnalysisController {
    private final LaboratoryAnalysisService service;

    public LaboratoryAnalysisController(LaboratoryAnalysisService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<LaboratoryAnalysisResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean archived) {
        return service.list(page, size, archived);
    }

    @GetMapping("/{id}")
    public LaboratoryAnalysisResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<LaboratoryAnalysisResponse> create(@Valid @RequestBody LaboratoryAnalysisRequest request) {
        LaboratoryAnalysisResponse response = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    public LaboratoryAnalysisResponse update(@PathVariable UUID id, @Valid @RequestBody LaboratoryAnalysisRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/publication")
    public LaboratoryAnalysisResponse publish(@PathVariable UUID id, @Valid @RequestBody PublicationRequest request) {
        return service.publish(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/restoration")
    public LaboratoryAnalysisResponse restore(@PathVariable UUID id) {
        return service.restore(id);
    }
}
