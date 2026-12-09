package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.CaseStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Entity @Table(name = "investigation_cases") @Getter @Setter
public class InvestigationCase extends BaseEntity {
    @Column(nullable = false, unique = true) private String caseNumber;
    @ManyToOne(optional = false) @JoinColumn(name = "claim_id") private Claim claim;
    @ManyToOne @JoinColumn(name = "assigned_to") private User assignedTo;
    @ManyToOne @JoinColumn(name = "created_by") private User createdBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private CaseStatus status = CaseStatus.OPEN;
    @Column(length = 10) private String priority = "MEDIUM";
    private LocalDate dueDate;
    @Column(columnDefinition = "TEXT") private String findings;
    @Column(columnDefinition = "TEXT") private String conclusion;
    private Instant closedAt;
}
