package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface FraudIndicatorRepository extends JpaRepository<FraudIndicator, Long> {
    List<FraudIndicator> findByClaimIdOrderByWeightDesc(Long claimId);
    List<FraudIndicator> findByClaimIdIn(Collection<Long> claimIds);
    List<FraudIndicator> findByCodeInAndClaimIdNot(Collection<String> codes, Long claimId);
    void deleteByClaimId(Long claimId);
}
