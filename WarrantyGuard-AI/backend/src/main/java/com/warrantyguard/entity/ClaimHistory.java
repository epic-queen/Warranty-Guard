package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "claim_history") @Getter @Setter
public class ClaimHistory extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "claim_id") private Claim claim;
    @Column(nullable = false, length = 60) private String action;
    @Column(length = 1000) private String detail;
    private String actor;
}
