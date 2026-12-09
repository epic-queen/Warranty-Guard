package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.Severity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "fraud_indicators") @Getter @Setter
public class FraudIndicator extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "claim_id") private Claim claim;
    @ManyToOne @JoinColumn(name = "analysis_id") private ClaimAnalysis analysis;
    @Column(nullable = false, length = 50) private String code;
    @Column(nullable = false) private String title;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) private Severity severity;
    private int weight;
    @Column(columnDefinition = "TEXT") private String evidence;
}
