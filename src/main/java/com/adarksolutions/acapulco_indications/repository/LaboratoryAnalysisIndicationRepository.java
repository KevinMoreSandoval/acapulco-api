package com.adarksolutions.acapulco_indications.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysisIndication;

public interface LaboratoryAnalysisIndicationRepository extends JpaRepository<LaboratoryAnalysisIndication, Long> {
    boolean existsByLaboratoryAnalysis_Id(UUID analysisId);
    Page<LaboratoryAnalysisIndication> findByLaboratoryAnalysis_Id(UUID analysisId, Pageable pageable);
    Optional<LaboratoryAnalysisIndication> findByIdAndLaboratoryAnalysis_Id(Long id, UUID analysisId);
}
