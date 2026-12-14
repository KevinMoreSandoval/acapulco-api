package com.adarksolutions.acapulco_indications.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import com.adarksolutions.acapulco_indications.audit.AuditRecorder;
import org.springframework.transaction.annotation.Transactional;

import com.adarksolutions.acapulco_indications.dto.request.RoleRequest;
import com.adarksolutions.acapulco_indications.dto.response.RoleResponse;
import com.adarksolutions.acapulco_indications.dto.response.RoleAuditResponse;
import com.adarksolutions.acapulco_indications.entity.Role;
import com.adarksolutions.acapulco_indications.repository.RoleRepository;

@Service
@Transactional(readOnly = true)
public class RoleService extends CrudService<Role, UUID, RoleRequest, RoleResponse> {

    public RoleService(RoleRepository repository, AuditRecorder audit) {
        super(repository, "roles", audit);
    }

    @Override
    protected Role newEntity() {
        return new Role();
    }

    @Override
    protected void apply(RoleRequest request, Role entity) {
        entity.setName(request.name().trim());
        entity.setDescription(request.description().trim());
    }

    @Override
    protected RoleResponse toResponse(Role entity) {
        return new RoleResponse(entity.getId(), entity.getName(), entity.getDescription(), entity.getCreatedAt());
    }

    @Override
    protected Object auditResponse(Role entity) {
        return new RoleAuditResponse(entity.getId(), entity.getName(), entity.getDescription(),
                java.util.Set.copyOf(entity.getPermissions()), entity.getCreatedAt());
    }
}
