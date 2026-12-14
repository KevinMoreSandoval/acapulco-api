package com.adarksolutions.acapulco_indications.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysisInterpretation;

public interface LaboratoryAnalysisInterpretationRepository extends JpaRepository<LaboratoryAnalysisInterpretation, Long> {
    boolean existsByLaboratoryAnalysis_Id(UUID analysisId);
    Page<LaboratoryAnalysisInterpretation> findByLaboratoryAnalysis_Id(UUID analysisId, Pageable pageable);
    Optional<LaboratoryAnalysisInterpretation> findByIdAndLaboratoryAnalysis_Id(Long id, UUID analysisId);
}
