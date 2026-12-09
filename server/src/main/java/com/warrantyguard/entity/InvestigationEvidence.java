package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "investigation_evidence") @Getter @Setter
public class InvestigationEvidence extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "case_id") private InvestigationCase investigationCase;
    @Column(nullable = false, length = 1000) private String description;
    // Optional link to an uploaded claim document that supports this evidence item
    @ManyToOne @JoinColumn(name = "document_id") private ClaimDocument document;
    @ManyToOne @JoinColumn(name = "added_by") private User addedBy;
}
