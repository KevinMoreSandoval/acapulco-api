package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.security.CatalogVisibility;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisInterpretationRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisInterpretationResponse;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysisInterpretation;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisInterpretationRepository;

@Service
@Transactional(readOnly = true)
public class LaboratoryAnalysisInterpretationService {
    private final LaboratoryAnalysisInterpretationRepository repository;
    private final LaboratoryAnalysisRepository analysisRepository;
    private final CatalogVisibility visibility;
    private final AuditRecorder audit;

    public LaboratoryAnalysisInterpretationService(LaboratoryAnalysisInterpretationRepository repository,
            LaboratoryAnalysisRepository analysisRepository, CatalogVisibility visibility, AuditRecorder audit) {
        this.repository = repository;
        this.analysisRepository = analysisRepository;
        this.visibility = visibility;
        this.audit = audit;
    }

    public PageResponse<LaboratoryAnalysisInterpretationResponse> list(UUID analysisId, int page, int size) {
        visibility.requireVisible(requireAnalysis(analysisId));
        return PageResponse.from(repository.findByLaboratoryAnalysis_Id(analysisId,
                PageRequest.of(page, size, Sort.by("displayOrder", "id"))).map(this::toResponse));
    }

    public LaboratoryAnalysisInterpretationResponse get(UUID analysisId, Long id) {
        visibility.requireVisible(requireAnalysis(analysisId));
        return toResponse(require(analysisId, id));
    }

    @Transactional
    public LaboratoryAnalysisInterpretationResponse create(UUID analysisId, LaboratoryAnalysisInterpretationRequest request) {
        var entity = new LaboratoryAnalysisInterpretation();
        entity.setLaboratoryAnalysis(requireEditableAnalysis(analysisId));
        apply(request, entity);
        var response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.CREATE, "laboratory-analysis-interpretations", response.id(), analysisId, null, audit.snapshot(response));
        return response;
    }

    @Transactional
    public LaboratoryAnalysisInterpretationResponse update(UUID analysisId, Long id, LaboratoryAnalysisInterpretationRequest request) {
        requireEditableAnalysis(analysisId);
        var entity = require(analysisId, id);
        String before = audit.snapshot(toResponse(entity));
        apply(request, entity);
        var response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.UPDATE, "laboratory-analysis-interpretations", id, analysisId, before, audit.snapshot(response));
        return response;
    }

    @Transactional
    public void delete(UUID analysisId, Long id) {
        requireEditableAnalysis(analysisId);
        var entity = require(analysisId, id);
        String before = audit.snapshot(toResponse(entity));
        repository.delete(entity);
        repository.flush();
        audit.record(AuditAction.DELETE, "laboratory-analysis-interpretations", id, analysisId, before, null);
    }

    private LaboratoryAnalysis requireAnalysis(UUID id) {
        return analysisRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Análisis", id));
    }

    private LaboratoryAnalysis requireEditableAnalysis(UUID id) {
        var analysis = analysisRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Análisis", id));
        visibility.requireActive(analysis);
        return analysis;
    }

    private LaboratoryAnalysisInterpretation require(UUID analysisId, Long id) {
        return repository.findByIdAndLaboratoryAnalysis_Id(id, analysisId)
                .orElseThrow(() -> new ResourceNotFoundException("interpretations", id));
    }

    private void apply(LaboratoryAnalysisInterpretationRequest request, LaboratoryAnalysisInterpretation entity) {
        entity.setInterpretation(request.interpretation().trim());
        entity.setDisplayOrder(request.displayOrder());
    }

    private LaboratoryAnalysisInterpretationResponse toResponse(LaboratoryAnalysisInterpretation entity) {
        return new LaboratoryAnalysisInterpretationResponse(entity.getId(), entity.getLaboratoryAnalysis().getId(),
                entity.getInterpretation(), entity.getDisplayOrder());
    }
}
