package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;
import java.time.Clock;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import org.springframework.security.access.AccessDeniedException;

import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.dto.request.LaboratoryAnalysisRequest;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisResponse;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.repository.AnalysisTypeRepository;
import com.adarksolutions.acapulco_indications.repository.SampleTypeRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisConditionRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisIndicationRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisInterpretationRepository;
import com.adarksolutions.acapulco_indications.exception.ResourceConflictException;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.request.PublicationRequest;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.security.CatalogVisibility;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Service
@Transactional(readOnly = true)
public class LaboratoryAnalysisService extends CrudService<LaboratoryAnalysis, UUID, LaboratoryAnalysisRequest, LaboratoryAnalysisResponse> {
    private final AnalysisTypeRepository analysisTypeRepository;
    private final LaboratoryAnalysisRepository analyses;
    private final CatalogVisibility visibility;
    private final SampleTypeRepository sampleTypes;
    private final LaboratoryAnalysisConditionRepository conditions;
    private final LaboratoryAnalysisIndicationRepository indications;
    private final LaboratoryAnalysisInterpretationRepository interpretations;
    private final Clock clock;

    public LaboratoryAnalysisService(LaboratoryAnalysisRepository repository,
            AnalysisTypeRepository analysisTypeRepository, CatalogVisibility visibility, AuditRecorder audit, SampleTypeRepository sampleTypes,
            LaboratoryAnalysisConditionRepository conditions, LaboratoryAnalysisIndicationRepository indications,
            LaboratoryAnalysisInterpretationRepository interpretations, Clock clock) {
        super(repository, "laboratory-analyses", audit);
        this.analysisTypeRepository = analysisTypeRepository;
        this.analyses = repository;
        this.visibility = visibility;
        this.sampleTypes = sampleTypes;
        this.conditions = conditions;
        this.indications = indications;
        this.interpretations = interpretations;
        this.clock = clock;
    }

    @Override
    public PageResponse<LaboratoryAnalysisResponse> list(int page, int size) {
        return list(page, size, false);
    }

    public PageResponse<LaboratoryAnalysisResponse> list(int page, int size, boolean archived) {
        if (archived && !visibility.canReadArchived()) throw new AccessDeniedException("No tienes permiso para consultar las pruebas archivadas.");
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        var result = archived ? analyses.findByArchivedAtIsNotNull(pageable)
                : visibility.canReadDrafts() ? analyses.findByArchivedAtIsNull(pageable)
                : analyses.findByStatusAndArchivedAtIsNull(PublicationStatus.PUBLISHED, pageable);
        return PageResponse.from(result.map(this::toResponse));
    }

    @Override
    public LaboratoryAnalysisResponse get(UUID id) {
        var analysis = require(id);
        visibility.requireVisible(analysis);
        return toResponse(analysis);
    }

    @Transactional
    public LaboratoryAnalysisResponse publish(UUID id, PublicationRequest request) {
        var analysis = requireForUpdate(id);
        visibility.requireActive(analysis);
        if (analysis.getStatus() == request.status()) {
            return toResponse(analysis);
        }
        if (request.status() == PublicationStatus.PUBLISHED) {
            var missing = new java.util.ArrayList<String>();
            if (!conditions.existsByLaboratoryAnalysis_Id(id)) missing.add("condición");
            if (!indications.existsByLaboratoryAnalysis_Id(id)) missing.add("indicación");
            if (!interpretations.existsByLaboratoryAnalysis_Id(id)) missing.add("interpretación");
            if (!missing.isEmpty()) {
                throw new ResourceConflictException("No se puede publicar la prueba. Debe tener al menos una condición, "
                        + "una indicación y una interpretación. Falta: " + String.join(", ", missing) + ".");
            }
        }
        String before = audit.snapshot(toResponse(analysis));
        analysis.setStatus(request.status());
        var response = toResponse(repository.saveAndFlush(analysis));
        var action = request.status() == PublicationStatus.PUBLISHED
                ? com.adarksolutions.acapulco_indications.audit.AuditAction.PUBLISH
                : com.adarksolutions.acapulco_indications.audit.AuditAction.UNPUBLISH;
        audit.record(action, "laboratory-analyses", id, id, before, audit.snapshot(response));
        return response;
    }

    @Override
    @Transactional
    public LaboratoryAnalysisResponse update(UUID id, LaboratoryAnalysisRequest request) {
        visibility.requireActive(requireForUpdate(id));
        return super.update(id, request);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        var analysis = requireForUpdate(id);
        if (analysis.getArchivedAt() != null) return;
        String before = audit.snapshot(toResponse(analysis));
        analysis.setArchivedAt(clock.instant());
        var response = toResponse(analyses.saveAndFlush(analysis));
        audit.record(AuditAction.ARCHIVE, "laboratory-analyses", id, id, before, audit.snapshot(response));
    }

    @Transactional
    public LaboratoryAnalysisResponse restore(UUID id) {
        var analysis = requireForUpdate(id);
        if (analysis.getArchivedAt() == null) return toResponse(analysis);
        String before = audit.snapshot(toResponse(analysis));
        analysis.setArchivedAt(null);
        analysis.setStatus(PublicationStatus.DRAFT);
        var response = toResponse(analyses.saveAndFlush(analysis));
        audit.record(AuditAction.RESTORE, "laboratory-analyses", id, id, before, audit.snapshot(response));
        return response;
    }

    private LaboratoryAnalysis requireForUpdate(UUID id) {
        return analyses.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Análisis", id));
    }

    @Override
    protected LaboratoryAnalysis newEntity() {
        return new LaboratoryAnalysis();
    }

    @Override
    protected void apply(LaboratoryAnalysisRequest request, LaboratoryAnalysis entity) {
        entity.setName(request.name().trim());
        entity.setDescription(request.description());
        entity.setAnalysisType(analysisTypeRepository.findById(request.analysisTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Tipo de análisis", request.analysisTypeId())));
        // Omitted preserves existing assignments for clients using the old request contract.
        // An explicit empty array removes all assignments.
        if (request.sampleTypeIds() != null) {
            var selected = new java.util.HashSet<com.adarksolutions.acapulco_indications.entity.SampleType>();
            for (Long id : new java.util.HashSet<>(request.sampleTypeIds())) {
                selected.add(sampleTypes.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tipo de muestra", id)));
            }
            entity.setSampleTypes(selected);
        }
    }

    @Override
    protected LaboratoryAnalysisResponse toResponse(LaboratoryAnalysis entity) {
        return new LaboratoryAnalysisResponse(entity.getId(), entity.getName(), entity.getDescription(),
                entity.getAnalysisType() == null ? null : entity.getAnalysisType().getId(), entity.getStatus(), entity.getCreatedAt(),
                entity.getSampleTypes().stream().map(com.adarksolutions.acapulco_indications.entity.SampleType::getId).sorted().toList(), entity.getArchivedAt());
    }
}
