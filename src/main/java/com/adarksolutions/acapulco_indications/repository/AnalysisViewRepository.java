package com.adarksolutions.acapulco_indications.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import com.adarksolutions.acapulco_indications.entity.AnalysisView;

public interface AnalysisViewRepository extends Repository<AnalysisView, Long> {
    AnalysisView save(AnalysisView view);
    Optional<AnalysisView> findFirstByAnalysisIdAndVisitorIdOrderByViewedAtDescIdDesc(UUID analysisId, UUID visitorId);
    Optional<AnalysisView> findFirstByAnalysisIdOrderByViewedAtDescIdDesc(UUID analysisId);

    @Query("""
            select count(v) as visits, count(distinct v.visitorId) as uniqueVisitors
            from AnalysisView v
            where v.viewedAt >= :from and v.viewedAt < :until
                and (:analysisId is null or v.analysisId = :analysisId)
            """)
    Totals totals(@Param("from") Instant from, @Param("until") Instant until,
            @Param("analysisId") UUID analysisId);

    @Query("""
            select v.analysisId as analysisId, count(v) as visits
            from AnalysisView v
            group by v.analysisId
            order by count(v) desc, v.analysisId asc
            """)
    List<PublicRanking> publicRanking();

    @Query("""
            select v.analysisId as analysisId, count(v) as visits,
                count(distinct v.visitorId) as uniqueVisitors
            from AnalysisView v
            where v.viewedAt >= :from and v.viewedAt < :until
                and (:analysisId is null or v.analysisId = :analysisId)
            group by v.analysisId
            order by count(v) desc, v.analysisId asc
            """)
    List<Ranking> ranking(@Param("from") Instant from, @Param("until") Instant until,
            @Param("analysisId") UUID analysisId, Pageable pageable);

    interface Totals {
        long getVisits();
        long getUniqueVisitors();
    }

    interface Ranking extends Totals {
        UUID getAnalysisId();
    }

    interface PublicRanking {
        UUID getAnalysisId();
        long getVisits();
    }
}
