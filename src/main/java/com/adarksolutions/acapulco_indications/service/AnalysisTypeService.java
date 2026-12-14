package com.adarksolutions.acapulco_indications.service;

import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.dto.request.AnalysisTypeRequest;
import com.adarksolutions.acapulco_indications.dto.response.AnalysisTypeResponse;
import com.adarksolutions.acapulco_indications.entity.AnalysisType;
import com.adarksolutions.acapulco_indications.repository.AnalysisTypeRepository;

@Service
@Transactional(readOnly = true)
public class AnalysisTypeService extends CrudService<AnalysisType, Long, AnalysisTypeRequest, AnalysisTypeResponse> {

    public AnalysisTypeService(AnalysisTypeRepository repository, AuditRecorder audit) {
        super(repository, "analysis-types", audit);
    }

    @Override
    protected AnalysisType newEntity() {
        return new AnalysisType();
    }

    @Override
    protected void apply(AnalysisTypeRequest request, AnalysisType entity) {
        entity.setName(request.name().trim());
        entity.setDescription(request.description());
    }

    @Override
    protected AnalysisTypeResponse toResponse(AnalysisType entity) {
        return new AnalysisTypeResponse(entity.getId(), entity.getName(), entity.getDescription(), entity.getCode());
    }
}
