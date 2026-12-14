package com.adarksolutions.acapulco_indications.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.adarksolutions.acapulco_indications.entity.SampleType;

public interface SampleTypeRepository extends JpaRepository<SampleType, Long> {
}
