package com.adarksolutions.acapulco_indications.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.adarksolutions.acapulco_indications.dto.response.DashboardStatisticsResponse;
import com.adarksolutions.acapulco_indications.dto.response.CategoryTestCountResponse;
import com.adarksolutions.acapulco_indications.entity.PublicationStatus;
import com.adarksolutions.acapulco_indications.repository.LaboratoryAnalysisRepository;
import com.adarksolutions.acapulco_indications.repository.UserRepository;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DashboardStatisticsService {
    private final LaboratoryAnalysisRepository analyses;
    private final UserRepository users;
    private final ViewStatisticsService viewStatistics;
    private final Clock clock;
    private final ZoneId zone;

    public DashboardStatisticsService(LaboratoryAnalysisRepository analyses, UserRepository users,
            ViewStatisticsService viewStatistics, Clock clock,
            @Value("${app.statistics.zone:America/Lima}") String zone) {
        this.analyses = analyses;
        this.users = users;
        this.viewStatistics = viewStatistics;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    public DashboardStatisticsResponse get() {
        var today = LocalDate.now(clock.withZone(zone));
        var statistics = viewStatistics.get(today.minusDays(29), today, null, 8);
        long total = analyses.countByArchivedAtIsNull();
        long published = analyses.countByStatusAndArchivedAtIsNull(PublicationStatus.PUBLISHED);
        var categories = analyses.countByCategory().stream().map(row -> new CategoryTestCountResponse(
                row.getCategoryId(), row.getName() == null ? "Sin categoría" : row.getName(), row.getTotalTests())).toList();
        return new DashboardStatisticsResponse(total, published, total - published,
                users.countByActiveTrue(), statistics.visits(), categories, statistics.mostViewed());
    }
}
