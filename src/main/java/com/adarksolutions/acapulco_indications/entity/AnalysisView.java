package com.adarksolutions.acapulco_indications.entity;

import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "analysis_views", indexes = {
        @Index(name = "idx_view_visitor", columnList = "analysis_id,visitor_id,viewed_at"),
        @Index(name = "idx_view_time", columnList = "viewed_at"),
        @Index(name = "idx_view_analysis_time", columnList = "analysis_id,viewed_at")
})
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AnalysisView {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Sin FK: el historial estadístico se conserva si se elimina la prueba.
    @Column(name = "analysis_id", nullable = false, updatable = false)
    private UUID analysisId;

    @Column(name = "analysis_name", nullable = false, updatable = false)
    private String analysisName;

    @Column(name = "visitor_id", nullable = false, updatable = false)
    private UUID visitorId;

    @Column(name = "viewed_at", nullable = false, updatable = false)
    private Instant viewedAt;

    public AnalysisView(UUID analysisId, String analysisName, UUID visitorId, Instant viewedAt) {
        this.analysisId = analysisId;
        this.analysisName = analysisName;
        this.visitorId = visitorId;
        this.viewedAt = viewedAt;
    }
}
