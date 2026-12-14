package com.adarksolutions.acapulco_indications.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.exception.ResourceConflictException;

@Component
public class CatalogVisibility {
    public boolean canReadDrafts() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(authority ->
                        authority.getAuthority().equals(Permission.CATALOG_READ_DRAFTS.name()));
    }

    public void requireVisible(LaboratoryAnalysis analysis) {
        if (analysis.getArchivedAt() != null ? !canReadArchived()
                : analysis.getStatus() != PublicationStatus.PUBLISHED && !canReadDrafts()) {
            throw new ResourceNotFoundException("Análisis", analysis.getId());
        }
    }

    public boolean canReadArchived() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return canReadDrafts() && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }

    public void requireActive(LaboratoryAnalysis analysis) {
        if (analysis.getArchivedAt() != null) {
            if (!canReadArchived()) throw new ResourceNotFoundException("Análisis", analysis.getId());
            throw new ResourceConflictException("La prueba está archivada. Restáurala desde Archivadas antes de modificarla o publicarla.");
        }
    }
}
