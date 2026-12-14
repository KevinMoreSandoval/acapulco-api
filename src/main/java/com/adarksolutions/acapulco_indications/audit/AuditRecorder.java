package com.adarksolutions.acapulco_indications.audit;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import tools.jackson.databind.ObjectMapper;
import com.adarksolutions.acapulco_indications.dto.response.AnalysisTypeResponse;
import com.adarksolutions.acapulco_indications.dto.response.SampleTypeResponse;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisResponse;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisConditionResponse;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisIndicationResponse;
import com.adarksolutions.acapulco_indications.dto.response.LaboratoryAnalysisInterpretationResponse;
import com.adarksolutions.acapulco_indications.dto.response.RoleResponse;
import com.adarksolutions.acapulco_indications.dto.response.RoleAuditResponse;
import com.adarksolutions.acapulco_indications.dto.response.UserResponse;
import com.adarksolutions.acapulco_indications.dto.response.UserRoleResponse;
import com.adarksolutions.acapulco_indications.dto.response.UserProfileResponse;
import com.adarksolutions.acapulco_indications.dto.response.RolePermissionsResponse;
import com.adarksolutions.acapulco_indications.dto.response.SecurityPolicyResponse;
import com.adarksolutions.acapulco_indications.entity.AuditLog;
import com.adarksolutions.acapulco_indications.repository.AuditLogRepository;
import com.adarksolutions.acapulco_indications.security.DatabasePrincipal;

@Service
public class AuditRecorder {
    private final AuditLogRepository repository;
    private final ObjectMapper mapper;

    public AuditRecorder(AuditLogRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public String snapshot(Object response) {
        if (response == null) {
            return null;
        }
        // Lista de DTOs segura: nunca serializar entidades JPA ni Requests con
        // contraseñas.
        if (response instanceof UserProfileResponse profile) {
            var values = new java.util.LinkedHashMap<String, Object>();
            values.put("userId", profile.userId());
            values.put("firstName", profile.firstName());
            values.put("lastName", profile.lastName());
            return mapper.writeValueAsString(values);
        }
        if (!(response instanceof AnalysisTypeResponse || response instanceof SampleTypeResponse || response instanceof LaboratoryAnalysisResponse
                || response instanceof LaboratoryAnalysisConditionResponse
                || response instanceof LaboratoryAnalysisIndicationResponse
                || response instanceof LaboratoryAnalysisInterpretationResponse
                || response instanceof RoleResponse || response instanceof RoleAuditResponse || response instanceof UserResponse
                || response instanceof UserRoleResponse || response instanceof RolePermissionsResponse
                || response instanceof SecurityPolicyResponse)) {
            throw new IllegalArgumentException("Tipo de snapshot de auditoría no permitido.");
        }
        return mapper.writeValueAsString(response);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordPasswordSetup(UUID userId, String email) {
        repository.save(new AuditLog(userId, email, "[]", AuditAction.SET_PASSWORD,
                "users", userId.toString(), null, null, null, "POST", "/api/v1/auth/password-setup"));
    }

    public Object id(Object response) {
        return switch (response) {
            case AnalysisTypeResponse value -> value.id();
            case SampleTypeResponse value -> value.id();
            case LaboratoryAnalysisResponse value -> value.id();
            case RoleResponse value -> value.id();
            case UserResponse value -> value.id();
            default -> throw new IllegalArgumentException("Recurso de auditoría no permitido.");
        };
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, String resource, Object resourceId,
            UUID analysisId, String before, String after) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        DatabasePrincipal principal = authentication != null
                && authentication.getPrincipal() instanceof DatabasePrincipal db ? db : null;
        String actor = principal == null ? "SYSTEM" : principal.getUsername();
        Set<String> roles = authentication == null ? Set.of()
                : authentication.getAuthorities().stream()
                        .map(authority -> authority.getAuthority()).filter(value -> value.startsWith("ROLE_"))
                        .map(value -> value.substring(5)).collect(Collectors.toCollection(java.util.TreeSet::new));

        var attributes = RequestContextHolder.getRequestAttributes();
        var request = attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
        repository.save(new AuditLog(principal == null ? null : principal.getUserId(), actor,
                mapper.writeValueAsString(roles), action, resource, resourceId.toString(), analysisId,
                before, after, request == null ? null : request.getMethod(),
                request == null ? null : request.getRequestURI()));
    }
}
