package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.ApprovalDecision;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "approvals") @Getter @Setter
public class Approval extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "case_id") private InvestigationCase investigationCase;
    @ManyToOne(optional = false) @JoinColumn(name = "manager_id") private User manager;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private ApprovalDecision decision;
    @Column(length = 2000) private String comments;
}
