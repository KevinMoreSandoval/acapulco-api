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
import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisConditionRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisConditionResponse;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysisCondition;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisConditionRepository;

@Service
@Transactional(readOnly = true)
public class LaboratoryAnalysisConditionService {
    private final LaboratoryAnalysisConditionRepository repository;
    private final LaboratoryAnalysisRepository analysisRepository;
    private final CatalogVisibility visibility;
    private final AuditRecorder audit;

    public LaboratoryAnalysisConditionService(LaboratoryAnalysisConditionRepository repository,
            LaboratoryAnalysisRepository analysisRepository, CatalogVisibility visibility, AuditRecorder audit) {
        this.repository = repository;
        this.analysisRepository = analysisRepository;
        this.visibility = visibility;
        this.audit = audit;
    }

    public PageResponse<LaboratoryAnalysisConditionResponse> list(UUID analysisId, int page, int size) {
        visibility.requireVisible(requireAnalysis(analysisId));
        return PageResponse.from(repository.findByLaboratoryAnalysis_Id(analysisId,
                PageRequest.of(page, size, Sort.by("displayOrder", "id"))).map(this::toResponse));
    }

    public LaboratoryAnalysisConditionResponse get(UUID analysisId, Long id) {
        visibility.requireVisible(requireAnalysis(analysisId));
        return toResponse(require(analysisId, id));
    }

    @Transactional
    public LaboratoryAnalysisConditionResponse create(UUID analysisId, LaboratoryAnalysisConditionRequest request) {
        var entity = new LaboratoryAnalysisCondition();
        entity.setLaboratoryAnalysis(requireEditableAnalysis(analysisId));
        apply(request, entity);
        var response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.CREATE, "laboratory-analysis-conditions", response.id(), analysisId, null, audit.snapshot(response));
        return response;
    }

    @Transactional
    public LaboratoryAnalysisConditionResponse update(UUID analysisId, Long id, LaboratoryAnalysisConditionRequest request) {
        requireEditableAnalysis(analysisId);
        var entity = require(analysisId, id);
        String before = audit.snapshot(toResponse(entity));
        apply(request, entity);
        var response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.UPDATE, "laboratory-analysis-conditions", id, analysisId, before, audit.snapshot(response));
        return response;
    }

    @Transactional
    public void delete(UUID analysisId, Long id) {
        requireEditableAnalysis(analysisId);
        var entity = require(analysisId, id);
        String before = audit.snapshot(toResponse(entity));
        repository.delete(entity);
        repository.flush();
        audit.record(AuditAction.DELETE, "laboratory-analysis-conditions", id, analysisId, before, null);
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

    private LaboratoryAnalysisCondition require(UUID analysisId, Long id) {
        return repository.findByIdAndLaboratoryAnalysis_Id(id, analysisId)
                .orElseThrow(() -> new ResourceNotFoundException("conditions", id));
    }

    private void apply(LaboratoryAnalysisConditionRequest request, LaboratoryAnalysisCondition entity) {
        entity.setCondition(request.condition().trim());
        entity.setDisplayOrder(request.displayOrder());
    }

    private LaboratoryAnalysisConditionResponse toResponse(LaboratoryAnalysisCondition entity) {
        return new LaboratoryAnalysisConditionResponse(entity.getId(), entity.getLaboratoryAnalysis().getId(),
                entity.getCondition(), entity.getDisplayOrder());
    }
}
