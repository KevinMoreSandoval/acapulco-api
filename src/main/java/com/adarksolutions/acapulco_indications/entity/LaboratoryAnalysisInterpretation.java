package com.adarksolutions.acapulco_indications.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "laboratory_analysis_interpretations")
@Getter
@Setter
public class LaboratoryAnalysisInterpretation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "laboratory_analysis_id")
    private LaboratoryAnalysis laboratoryAnalysis;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String interpretation;

    @Column(name = "display_order")
    private Integer displayOrder;
}
