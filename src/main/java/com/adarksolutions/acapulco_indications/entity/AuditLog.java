package com.adarksolutions.acapulco_indications.entity;

import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import com.adarksolutions.acapulco_indications.audit.AuditAction;

@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_time", columnList = "occurred_at"),
        @Index(name = "idx_audit_resource", columnList = "resource,resource_id"),
        @Index(name = "idx_audit_actor", columnList = "actor_id,occurred_at"),
        @Index(name = "idx_audit_analysis", columnList = "analysis_id,occurred_at")
})
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    // Se conservan como valores; borrar una cuenta no elimina su historial.
    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "actor_email", nullable = false, updatable = false)
    private String actorEmail;

    @Column(name = "actor_roles", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String actorRoles;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private AuditAction action;

    @Column(nullable = false, updatable = false, length = 80)
    private String resource;

    @Column(name = "resource_id", nullable = false, updatable = false, length = 100)
    private String resourceId;

    @Column(name = "analysis_id", updatable = false)
    private UUID analysisId;

    @Column(name = "credentials_changed", nullable = false, updatable = false)
    private boolean credentialsChanged;

    @Column(name = "before_values", updatable = false, columnDefinition = "TEXT")
    private String beforeValues;

    @Column(name = "after_values", updatable = false, columnDefinition = "TEXT")
    private String afterValues;

    @Column(name = "request_method", updatable = false, length = 10)
    private String requestMethod;

    @Column(name = "request_path", updatable = false, columnDefinition = "TEXT")
    private String requestPath;

    public AuditLog(UUID actorId, String actorEmail, String actorRoles, AuditAction action,
            String resource, String resourceId, UUID analysisId, String beforeValues,
            String afterValues, String requestMethod, String requestPath) {
        this.occurredAt = Instant.now();
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.actorRoles = actorRoles;
        this.action = action;
        this.resource = resource;
        this.resourceId = resourceId;
        this.analysisId = analysisId;
        this.credentialsChanged = resource.equals("users")
                && (action == AuditAction.CREATE || action == AuditAction.UPDATE || action == AuditAction.SET_PASSWORD);
        this.beforeValues = beforeValues;
        this.afterValues = afterValues;
        this.requestMethod = requestMethod;
        this.requestPath = requestPath;
    }
}
