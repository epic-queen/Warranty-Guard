package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Common id + creation timestamp inherited by every table. */
@MappedSuperclass
@Getter @Setter
public abstract class BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // Runs automatically just before the first INSERT
    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
