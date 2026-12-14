package com.adarksolutions.acapulco_indications.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.AnalysisType;

public interface AnalysisTypeRepository extends JpaRepository<AnalysisType, Long> {
}
