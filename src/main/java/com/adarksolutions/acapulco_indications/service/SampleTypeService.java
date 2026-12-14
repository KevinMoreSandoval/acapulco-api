package com.adarksolutions.acapulco_indications.service;

import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.dto.request.SampleTypeRequest;
import com.adarksolutions.acapulco_indications.dto.response.SampleTypeResponse;
import com.adarksolutions.acapulco_indications.entity.SampleType;
import com.adarksolutions.acapulco_indications.repository.SampleTypeRepository;

@Service
@Transactional(readOnly = true)
public class SampleTypeService extends CrudService<SampleType, Long, SampleTypeRequest, SampleTypeResponse> {

    public SampleTypeService(SampleTypeRepository repository, AuditRecorder audit) {
        super(repository, "sample-types", audit);
    }

    @Override
    protected SampleType newEntity() {
        return new SampleType();
    }

    @Override
    protected void apply(SampleTypeRequest request, SampleType entity) {
        entity.setName(request.name().trim());
        entity.setDescription(request.description());
    }

    @Override
    protected SampleTypeResponse toResponse(SampleType entity) {
        return new SampleTypeResponse(entity.getId(), entity.getName(), entity.getDescription());
    }
}
