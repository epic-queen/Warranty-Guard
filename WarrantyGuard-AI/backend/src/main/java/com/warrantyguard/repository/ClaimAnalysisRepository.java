package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface ClaimAnalysisRepository extends JpaRepository<ClaimAnalysis, Long> {
    Optional<ClaimAnalysis> findTopByClaimIdOrderByIdDesc(Long claimId);
    List<ClaimAnalysis> findByClaimIdOrderByIdDesc(Long claimId);
}
