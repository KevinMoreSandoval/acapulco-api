package com.adarksolutions.acapulco_indications.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.adarksolutions.acapulco_indications.dto.response.MostViewedAnalysisResponse;
import com.adarksolutions.acapulco_indications.dto.response.PublicAnalysisPopularityResponse;
import com.adarksolutions.acapulco_indications.dto.response.ViewStatisticsResponse;
import com.adarksolutions.acapulco_indications.repository.AnalysisViewRepository;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ViewStatisticsService {
    private final AnalysisViewRepository views;
    private final LaboratoryAnalysisRepository analyses;
    private final Clock clock;
    private final ZoneId zone;

    public ViewStatisticsService(AnalysisViewRepository views, LaboratoryAnalysisRepository analyses,
            Clock clock, @Value("${app.statistics.zone:America/Lima}") String zone) {
        this.views = views;
        this.analyses = analyses;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    public ViewStatisticsResponse get(LocalDate from, LocalDate to, UUID analysisId, int limit) {
        LocalDate end = to == null ? LocalDate.now(clock.withZone(zone)) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= 366) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El período debe estar ordenado y abarcar como máximo 366 días.");
        }
        var firstInstant = start.atStartOfDay(zone).toInstant();
        var until = end.plusDays(1).atStartOfDay(zone).toInstant();
        var totals = views.totals(firstInstant, until, analysisId);
        var ranking = views.ranking(firstInstant, until, analysisId, PageRequest.of(0, limit));
        var names = new HashMap<UUID, String>();
        analyses.findAllById(ranking.stream().map(AnalysisViewRepository.Ranking::getAnalysisId).toList())
                .forEach(analysis -> names.put(analysis.getId(), analysis.getName()));
        var mostViewed = ranking.stream().map(row -> {
            String name = names.get(row.getAnalysisId());
            if (name == null) {
                name = views.findFirstByAnalysisIdOrderByViewedAtDescIdDesc(row.getAnalysisId())
                        .orElseThrow().getAnalysisName();
            }
            return new MostViewedAnalysisResponse(row.getAnalysisId(), name, row.getVisits(), row.getUniqueVisitors());
        }).toList();
        return new ViewStatisticsResponse(start, end, zone.getId(), totals.getVisits(),
                totals.getUniqueVisitors(), mostViewed);
    }

    public java.util.List<PublicAnalysisPopularityResponse> publicRanking() {
        Set<UUID> publishedIds = analyses.findAllByStatusAndArchivedAtIsNull(PublicationStatus.PUBLISHED).stream()
                .map(analysis -> analysis.getId())
                .collect(Collectors.toSet());
        return views.publicRanking().stream()
                .filter(row -> publishedIds.contains(row.getAnalysisId()))
                .map(row -> new PublicAnalysisPopularityResponse(row.getAnalysisId(), row.getVisits()))
                .toList();
    }
}
