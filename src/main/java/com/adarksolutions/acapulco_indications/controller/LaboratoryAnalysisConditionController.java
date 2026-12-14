package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisConditionRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisConditionResponse;
import com.adarksolutions.acapulco_indications.service.LaboratoryAnalysisConditionService;

@RestController
@RequestMapping("/api/v1/laboratory-analyses/{analysisId}/conditions")
public class LaboratoryAnalysisConditionController {
    private final LaboratoryAnalysisConditionService service;

    public LaboratoryAnalysisConditionController(LaboratoryAnalysisConditionService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<LaboratoryAnalysisConditionResponse> list(@PathVariable UUID analysisId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(analysisId, page, size);
    }

    @GetMapping("/{id}")
    public LaboratoryAnalysisConditionResponse get(@PathVariable UUID analysisId, @PathVariable Long id) {
        return service.get(analysisId, id);
    }

    @PostMapping
    public ResponseEntity<LaboratoryAnalysisConditionResponse> create(@PathVariable UUID analysisId,
            @Valid @RequestBody LaboratoryAnalysisConditionRequest request) {
        LaboratoryAnalysisConditionResponse response = service.create(analysisId, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    public LaboratoryAnalysisConditionResponse update(@PathVariable UUID analysisId, @PathVariable Long id,
            @Valid @RequestBody LaboratoryAnalysisConditionRequest request) {
        return service.update(analysisId, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID analysisId, @PathVariable Long id) {
        service.delete(analysisId, id);
        return ResponseEntity.noContent().build();
    }
}
