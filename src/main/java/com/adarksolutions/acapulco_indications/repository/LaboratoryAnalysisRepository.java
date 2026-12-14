package com.adarksolutions.acapulco_indications.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.entity.LaboratoryAnalysis;

public interface LaboratoryAnalysisRepository extends JpaRepository<LaboratoryAnalysis, UUID> {
    long countByArchivedAtIsNull();
    long countByStatusAndArchivedAtIsNull(PublicationStatus status);

    @Query("""
            select t.id as categoryId, t.name as name, count(a) as totalTests
            from LaboratoryAnalysis a left join a.analysisType t
            where a.archivedAt is null
            group by t.id, t.name
            order by count(a) desc, t.id asc
            """)
    List<CategoryCount> countByCategory();

    interface CategoryCount {
        Long getCategoryId();
        String getName();
        long getTotalTests();
    }
    Page<LaboratoryAnalysis> findByArchivedAtIsNull(Pageable pageable);
    Page<LaboratoryAnalysis> findByArchivedAtIsNotNull(Pageable pageable);
    Page<LaboratoryAnalysis> findByStatusAndArchivedAtIsNull(PublicationStatus status, Pageable pageable);
    List<LaboratoryAnalysis> findAllByStatusAndArchivedAtIsNull(PublicationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LaboratoryAnalysis a where a.id = :id")
    Optional<LaboratoryAnalysis> findByIdForUpdate(@Param("id") UUID id);
}
