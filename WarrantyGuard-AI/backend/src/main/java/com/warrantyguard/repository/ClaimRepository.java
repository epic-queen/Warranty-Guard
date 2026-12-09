package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** JpaSpecificationExecutor lets the list/dashboards build dynamic filters without hand-written SQL. */
public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {
    Optional<Claim> findByClaimNumberIgnoreCase(String claimNumber);
    boolean existsByClaimNumber(String claimNumber);
    List<Claim> findBySerialNumberIgnoreCase(String serial);
    List<Claim> findBySerialNumberIgnoreCaseAndIdNot(String serial, Long id);
    List<Claim> findByCustomerIdAndIdNot(Long customerId, Long id);
    List<Claim> findByCustomerIdAndClaimDateGreaterThanEqualAndIdNot(Long customerId, LocalDate since, Long id);
    List<Claim> findByServiceCenterIgnoreCaseAndClaimDateGreaterThanEqualAndIdNot(String sc, LocalDate since, Long id);
    List<Claim> findTop10ByRiskScoreNotNullOrderByRiskScoreDesc();

    // Claims from OTHER customers that share this customer phone number or street address
    @Query("select c from Claim c where c.customer.id <> :cid and ((:phone <> '' and c.customer.phone = :phone) or (:addr <> '' and lower(c.customer.address) = lower(:addr)))")
    List<Claim> findSharedContact(@Param("cid") Long cid, @Param("phone") String phone, @Param("addr") String addr);

    // Historical claim amounts for the same product category (used for the amount-anomaly rule)
    @Query("select c.claimAmount from Claim c where c.product.category = :cat and c.id <> :id and c.claimAmount is not null")
    List<BigDecimal> amountsForCategory(@Param("cat") String cat, @Param("id") Long id);

    @Query("select c from Claim c where c.customer.postalCode = :pc and c.claimDate >= :since and c.id <> :id")
    List<Claim> findByPostalSince(@Param("pc") String postalCode, @Param("since") LocalDate since, @Param("id") Long id);
}
