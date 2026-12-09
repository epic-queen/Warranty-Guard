package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** Warranty registration for ONE physical unit, identified by its unique serial number. */
@Entity @Table(name = "warranties") @Getter @Setter
public class Warranty extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "product_id") private Product product;
    @ManyToOne @JoinColumn(name = "customer_id") private Customer customer;
    @Column(nullable = false, unique = true) private String serialNumber;
    private LocalDate purchaseDate;
    @Column(nullable = false) private LocalDate startDate;
    @Column(nullable = false) private LocalDate endDate;
    private String coverageType;
    private boolean active = true;
}
