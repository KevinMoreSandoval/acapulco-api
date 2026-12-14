package com.adarksolutions.acapulco_indications.service;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.entity.AnalysisView;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.exception.ResourceNotFoundException;
import com.adarksolutions.acapulco_indications.repository.AnalysisViewRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;

@Service
public class AnalysisViewService {
    private static final Duration DEDUPLICATION_WINDOW = Duration.ofMinutes(30);
    private final LaboratoryAnalysisRepository analyses;
    private final AnalysisViewRepository views;
    private final Clock clock;

    public AnalysisViewService(LaboratoryAnalysisRepository analyses, AnalysisViewRepository views, Clock clock) {
        this.analyses = analyses;
        this.views = views;
        this.clock = clock;
    }

    @Transactional
    public void record(UUID analysisId, UUID visitorId) {
        // El bloqueo en BD serializa la comprobación y el insert incluso entre varias instancias.
        var analysis = analyses.findByIdForUpdate(analysisId)
                .orElseThrow(() -> new ResourceNotFoundException("Análisis", analysisId));
        if (analysis.getArchivedAt() != null || analysis.getStatus() != PublicationStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Análisis", analysisId);
        }
        var now = clock.instant();
        var latest = views.findFirstByAnalysisIdAndVisitorIdOrderByViewedAtDescIdDesc(analysisId, visitorId);
        if (latest.isPresent() && latest.get().getViewedAt().isAfter(now.minus(DEDUPLICATION_WINDOW))) {
            return;
        }
        views.save(new AnalysisView(analysisId, analysis.getName(), visitorId, now));
    }
}
