package com.adarksolutions.acapulco_indications.controller;

import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.adarksolutions.acapulco_indications.dto.request.AnalysisViewRequest;
import com.adarksolutions.acapulco_indications.service.AnalysisViewService;

@RestController
@RequestMapping("/api/v1/laboratory-analyses/{analysisId}/views")
public class AnalysisViewController {
    private final AnalysisViewService service;

    public AnalysisViewController(AnalysisViewService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Void> record(@PathVariable UUID analysisId,
            @Valid @RequestBody AnalysisViewRequest request) {
        service.record(analysisId, request.visitorId());
        // Misma respuesta para visitas nuevas y repetidas; no expone actividad del visitante.
        return ResponseEntity.noContent().build();
    }
}
