package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "audit_logs") @Getter @Setter
public class AuditLog extends BaseEntity {
    private String username;
    @Column(nullable = false, length = 60) private String action;
    private String entityType;
    private String entityId;
    @Column(length = 1000) private String detail;
    private String ipAddress;
}
