package com.adarksolutions.acapulco_indications.entity;

import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "laboratory_analysis")
@Getter
@Setter
public class LaboratoryAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    private String description;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    private Instant archivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'DRAFT'")
    private PublicationStatus status = PublicationStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "analysis_type_id")
    private AnalysisType analysisType;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "laboratory_analysis_sample_types",
            joinColumns = @JoinColumn(name = "laboratory_analysis_id"),
            inverseJoinColumns = @JoinColumn(name = "sample_type_id"))
    private Set<SampleType> sampleTypes = new HashSet<>();

    @OneToMany(mappedBy = "laboratoryAnalysis")
    private List<LaboratoryAnalysisCondition> conditions;

    @OneToMany(mappedBy = "laboratoryAnalysis")
    private List<LaboratoryAnalysisIndication> indications;

    @OneToMany(mappedBy = "laboratoryAnalysis")
    private List<LaboratoryAnalysisInterpretation> interpretations;

}
