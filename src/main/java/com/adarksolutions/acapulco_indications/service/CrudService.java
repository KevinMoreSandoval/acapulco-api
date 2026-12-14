package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisResponse;

@Transactional(readOnly = true)
public abstract class CrudService<E, ID, Q, R> {
    protected final JpaRepository<E, ID> repository;
    private final String resource;
    protected final AuditRecorder audit;

    protected CrudService(JpaRepository<E, ID> repository, String resource, AuditRecorder audit) {
        this.repository = repository;
        this.resource = resource;
        this.audit = audit;
    }

    public PageResponse<R> list(int page, int size) {
        return PageResponse.from(repository.findAll(
                PageRequest.of(page, size, Sort.by("id"))).map(this::toResponse));
    }

    public R get(ID id) {
        return toResponse(require(id));
    }

    @Transactional
    public R create(Q request) {
        E entity = newEntity();
        apply(request, entity);
        R response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.CREATE, resource, audit.id(response), analysisId(response),
                null, audit.snapshot(auditResponse(entity)));
        return response;
    }

    @Transactional
    public R update(ID id, Q request) {
        E entity = require(id);
        String before = audit.snapshot(auditResponse(entity));
        apply(request, entity);
        R response = toResponse(repository.saveAndFlush(entity));
        audit.record(AuditAction.UPDATE, resource, id, analysisId(response), before, audit.snapshot(auditResponse(entity)));
        return response;
    }

    @Transactional
    public void delete(ID id) {
        E entity = require(id);
        R response = toResponse(entity);
        String before = audit.snapshot(auditResponse(entity));
        repository.delete(entity);
        repository.flush();
        audit.record(AuditAction.DELETE, resource, id, analysisId(response), before, null);
    }

    private UUID analysisId(R response) {
        return response instanceof LaboratoryAnalysisResponse analysis ? analysis.id() : null;
    }

    protected Object auditResponse(E entity) {
        return toResponse(entity);
    }

    protected E require(ID id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException(resource, id));
    }

    protected abstract E newEntity();
    protected abstract void apply(Q request, E entity);
    protected abstract R toResponse(E entity);
}

