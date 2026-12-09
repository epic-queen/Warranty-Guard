package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface InvestigationCaseRepository extends JpaRepository<InvestigationCase, Long> {
    List<InvestigationCase> findAllByOrderByIdDesc();
    List<InvestigationCase> findByAssignedToIdOrderByIdDesc(Long userId);
    List<InvestigationCase> findByClaimIdOrderByIdDesc(Long claimId);
    boolean existsByClaimIdAndStatusNot(Long claimId, CaseStatus status);
    List<InvestigationCase> findByStatusNotAndDueDateLessThanEqual(CaseStatus status, LocalDate date);
    boolean existsByCaseNumber(String caseNumber);
}
