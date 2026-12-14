package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisInterpretationRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisInterpretationResponse;
import com.adarksolutions.acapulco_indications.service.LaboratoryAnalysisInterpretationService;

@RestController
@RequestMapping("/api/v1/laboratory-analyses/{analysisId}/interpretations")
public class LaboratoryAnalysisInterpretationController {
    private final LaboratoryAnalysisInterpretationService service;

    public LaboratoryAnalysisInterpretationController(LaboratoryAnalysisInterpretationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<LaboratoryAnalysisInterpretationResponse> list(@PathVariable UUID analysisId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(analysisId, page, size);
    }

    @GetMapping("/{id}")
    public LaboratoryAnalysisInterpretationResponse get(@PathVariable UUID analysisId, @PathVariable Long id) {
        return service.get(analysisId, id);
    }

    @PostMapping
    public ResponseEntity<LaboratoryAnalysisInterpretationResponse> create(@PathVariable UUID analysisId,
            @Valid @RequestBody LaboratoryAnalysisInterpretationRequest request) {
        LaboratoryAnalysisInterpretationResponse response = service.create(analysisId, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    public LaboratoryAnalysisInterpretationResponse update(@PathVariable UUID analysisId, @PathVariable Long id,
            @Valid @RequestBody LaboratoryAnalysisInterpretationRequest request) {
        return service.update(analysisId, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID analysisId, @PathVariable Long id) {
        service.delete(analysisId, id);
        return ResponseEntity.noContent().build();
    }
}
