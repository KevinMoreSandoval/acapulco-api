package com.adarksolutions.acapulco_indications.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import com.adarksolutions.acapulco_indications.audit.AuditAction;
import com.adarksolutions.acapulco_indications.dto.PageResponse;
import com.adarksolutions.acapulco_indications.dto.response.AuditLogResponse;
import com.adarksolutions.acapulco_indications.entity.AuditLog;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.AuditLogRepository;

@Service
@Transactional(readOnly = true)
public class AuditLogService {
    private final AuditLogRepository repository;
    private final ObjectMapper mapper;

    public AuditLogService(AuditLogRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public PageResponse<AuditLogResponse> list(String resource, String resourceId, UUID analysisId,
            UUID actorId, AuditAction action, Instant from, Instant to, int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from debe ser anterior o igual a to.");
        }
        Specification<AuditLog> filter = (root, query, builder) -> {
            var conditions = new ArrayList<Predicate>();
            if (resource != null) conditions.add(builder.equal(root.get("resource"), resource));
            if (resourceId != null) conditions.add(builder.equal(root.get("resourceId"), resourceId));
            if (analysisId != null) conditions.add(builder.equal(root.get("analysisId"), analysisId));
            if (actorId != null) conditions.add(builder.equal(root.get("actorId"), actorId));
            if (action != null) conditions.add(builder.equal(root.get("action"), action));
            if (from != null) conditions.add(builder.greaterThanOrEqualTo(root.get("occurredAt"), from));
            if (to != null) conditions.add(builder.lessThanOrEqualTo(root.get("occurredAt"), to));
            return builder.and(conditions.toArray(Predicate[]::new));
        };
        return PageResponse.from(repository.findAll(filter,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id"))).map(this::response));
    }

    public AuditLogResponse get(Long id) {
        return response(repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Auditoría", id)));
    }

    private AuditLogResponse response(AuditLog entry) {
        Set<String> roles = new java.util.TreeSet<>();
        mapper.readTree(entry.getActorRoles()).forEach(role -> roles.add(role.asText()));
        return new AuditLogResponse(entry.getId(), entry.getOccurredAt(), entry.getActorId(),
                entry.getActorEmail(), roles, entry.getAction(), entry.getResource(), entry.getResourceId(),
                entry.getAnalysisId(), entry.isCredentialsChanged(),
                entry.getBeforeValues() == null ? null : mapper.readTree(entry.getBeforeValues()),
                entry.getAfterValues() == null ? null : mapper.readTree(entry.getAfterValues()),
                entry.getRequestMethod(), entry.getRequestPath());
    }
}
