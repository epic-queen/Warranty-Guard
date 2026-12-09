package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {
    List<ClaimDocument> findByClaimIdOrderByIdAsc(Long claimId);
    List<ClaimDocument> findBySha256AndClaimIdNot(String sha256, Long claimId);
    List<ClaimDocument> findByExtractedInvoiceNumberIgnoreCaseAndClaimIdNot(String invoiceNumber, Long claimId);
    List<ClaimDocument> findByImageHashIsNotNullAndClaimIdNot(Long claimId);
}
