package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.RiskCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** One row per analysis run, so the full scoring history of a claim is preserved. */
@Entity @Table(name = "claim_analysis") @Getter @Setter
public class ClaimAnalysis extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "claim_id") private Claim claim;
    @Column(nullable = false) private int riskScore;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private RiskCategory riskCategory;
    private int confidence;
    @Column(columnDefinition = "TEXT") private String summary;
    @Column(columnDefinition = "TEXT") private String recommendations;
    @Column(columnDefinition = "TEXT") private String limitations;
}
