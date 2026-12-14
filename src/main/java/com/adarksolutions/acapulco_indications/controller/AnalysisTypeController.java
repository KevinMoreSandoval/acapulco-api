package com.adarksolutions.acapulco_indications.controller;

import java.net.URI;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.AnalysisTypeRequest;
import com.adarksolutions.acapulco_indications.dto.response.AnalysisTypeResponse;
import com.adarksolutions.acapulco_indications.service.AnalysisTypeService;

@RestController
@RequestMapping("/api/v1/analysis-types")
public class AnalysisTypeController {
    private final AnalysisTypeService service;

    public AnalysisTypeController(AnalysisTypeService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AnalysisTypeResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(page, size);
    }

    @GetMapping("/{id}")
    public AnalysisTypeResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<AnalysisTypeResponse> create(@Valid @RequestBody AnalysisTypeRequest request) {
        AnalysisTypeResponse response = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    public AnalysisTypeResponse update(@PathVariable Long id, @Valid @RequestBody AnalysisTypeRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
