package com.warrantyguard.entity;

import com.warrantyguard.entity.Enums.*;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity @Table(name = "claims") @Getter @Setter
public class Claim extends BaseEntity {
    @Column(nullable = false, unique = true) private String claimNumber;
    @ManyToOne(optional = false) @JoinColumn(name = "customer_id") private Customer customer;
    @ManyToOne @JoinColumn(name = "product_id") private Product product;
    // Null when the serial number does not exist in the warranty register (itself a red flag)
    @ManyToOne @JoinColumn(name = "warranty_id") private Warranty warranty;
    @Column(nullable = false) private String serialNumber;
    private LocalDate purchaseDate;
    private LocalDate damageDate;
    @Column(nullable = false) private LocalDate claimDate;
    @Column(length = 2000) private String failureDescription;
    @Column(length = 2000) private String damageDetails;
    private BigDecimal claimAmount;
    private String serviceCenter;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private ClaimStatus status = ClaimStatus.SUBMITTED;
    // Latest AI/rule-engine result, denormalised here for fast list filtering
    private Integer riskScore;
    @Enumerated(EnumType.STRING) @Column(length = 20) private RiskCategory riskCategory;
    @ManyToOne @JoinColumn(name = "created_by") private User createdBy;
    private Instant updatedAt;
}
