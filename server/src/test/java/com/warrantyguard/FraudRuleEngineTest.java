package com.warrantyguard;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.ClaimStatus;
import com.warrantyguard.entity.Enums.RiskCategory;
import com.warrantyguard.repository.ClaimDocumentRepository;
import com.warrantyguard.repository.ClaimRepository;
import com.warrantyguard.service.FraudAnalysisService;
import com.warrantyguard.service.FraudRuleEngine;
import com.warrantyguard.service.FraudRuleEngine.Draft;
import com.warrantyguard.service.ImageForensics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

class FraudRuleEngineTest {
    private ClaimRepository claims;
    private FraudRuleEngine engine;
    private Claim claim;

    @BeforeEach
    void setUp() {
        claims = Mockito.mock(ClaimRepository.class);   // un-stubbed repository methods return empty lists
        engine = new FraudRuleEngine(claims, Mockito.mock(ClaimDocumentRepository.class), new ImageForensics(), new AppProperties());

        Customer cust = new Customer(); cust.setId(1L); cust.setName("Test Customer");
        Product prod = new Product(); prod.setId(1L); prod.setName("Phone"); prod.setCategory("Phones");
        Warranty w = new Warranty();
        w.setSerialNumber("SN-ABC-123"); w.setProduct(prod); w.setCustomer(cust);
        w.setPurchaseDate(LocalDate.now().minusYears(2)); w.setStartDate(LocalDate.now().minusYears(2)); w.setEndDate(LocalDate.now().minusDays(10));
        claim = new Claim();
        claim.setId(10L); claim.setClaimNumber("CLM-2026-AAAAAA"); claim.setCustomer(cust); claim.setProduct(prod); claim.setWarranty(w);
        claim.setSerialNumber("SN-ABC-123"); claim.setPurchaseDate(w.getPurchaseDate()); claim.setClaimDate(LocalDate.now());
        claim.setClaimAmount(BigDecimal.valueOf(100)); claim.setStatus(ClaimStatus.SUBMITTED);
    }

    private List<String> codes() { return engine.evaluate(claim, List.of()).stream().map(Draft::code).toList(); }

    @Test void flagsExpiredWarrantyAndMissingDocuments() {
        List<String> c = codes();
        assertTrue(c.contains("WARRANTY_EXPIRED"));
        assertTrue(c.contains("MISSING_DOCUMENTS"));
        assertFalse(c.contains("DUPLICATE_SERIAL"));
    }

    @Test void flagsDuplicateSerialWithEvidence() {
        Claim other = new Claim();
        other.setId(11L); other.setClaimNumber("CLM-2026-BBBBBB"); other.setStatus(ClaimStatus.APPROVED); other.setClaimDate(LocalDate.now().minusDays(30));
        when(claims.findBySerialNumberIgnoreCaseAndIdNot(eq("SN-ABC-123"), eq(10L))).thenReturn(List.of(other));
        Draft d = engine.evaluate(claim, List.of()).stream().filter(x -> x.code().equals("DUPLICATE_SERIAL")).findFirst().orElseThrow();
        assertTrue(d.evidence().contains("CLM-2026-BBBBBB"));   // evidence names the exact conflicting record
    }

    @Test void flagsDamageBeforePurchase() {
        claim.setDamageDate(claim.getPurchaseDate().minusDays(5));
        assertTrue(codes().contains("DAMAGE_BEFORE_PURCHASE"));
    }

    @Test void categoryBoundaries() {
        FraudAnalysisService s = new FraudAnalysisService(null, null, null, null, null, null, null, null, new AppProperties());
        assertEquals(RiskCategory.LOW, s.categorize(24));
        assertEquals(RiskCategory.MEDIUM, s.categorize(25));
        assertEquals(RiskCategory.HIGH, s.categorize(50));
        assertEquals(RiskCategory.CRITICAL, s.categorize(75));
    }
}
