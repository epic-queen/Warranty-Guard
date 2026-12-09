package com.warrantyguard.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.warrantyguard.entity.Enums.DocType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity @Table(name = "claim_documents") @Getter @Setter
public class ClaimDocument extends BaseEntity {
    @ManyToOne(optional = false) @JoinColumn(name = "claim_id") private Claim claim;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private DocType docType;
    private String originalFilename;
    // Server-side path is never exposed to the browser
    @JsonIgnore private String storedPath;
    private String contentType;
    private long sizeBytes;
    @Column(nullable = false, length = 64) private String sha256;
    @Column(columnDefinition = "LONGTEXT") private String extractedText;
    private String extractedInvoiceNumber;
    private LocalDate extractedInvoiceDate;
    private BigDecimal extractedAmount;
    @Column(length = 32) private String imageHash;
    @Column(length = 1000) private String tamperNote;
    @Column(length = 20) private String ocrStatus;
    private boolean verified;
}
