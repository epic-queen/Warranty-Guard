package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "investigation_notes") @Getter @Setter
public class InvestigationNote extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "case_id") private InvestigationCase investigationCase;
    @ManyToOne(optional = false) @JoinColumn(name = "author_id") private User author;
    @Column(nullable = false, columnDefinition = "TEXT") private String content;
}
