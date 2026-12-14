package com.adarksolutions.acapulco_indications.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;
import com.adarksolutions.acapulco_indications.entity.AuditLog;

// Sin métodos de actualización o borrado.
public interface AuditLogRepository extends Repository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
    AuditLog save(AuditLog entry);
    Optional<AuditLog> findById(Long id);
}
