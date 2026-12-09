package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.repository.*;
import com.warrantyguard.service.FraudRuleEngine.Draft;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Orchestrates one analysis run: rules -> score -> category -> confidence -> persisted explanation.
 * The result ROUTES a claim to investigators; it never approves, rejects or accuses.
 */
@Service
@RequiredArgsConstructor
public class FraudAnalysisService {
    private final FraudRuleEngine engine;
    private final ClaimDocumentRepository docRepo;
    private final ClaimAnalysisRepository analysisRepo;
    private final FraudIndicatorRepository indicatorRepo;
    private final ClaimRepository claimRepo;
    private final ClaimHistoryService history;
    private final NotificationService notifications;
    private final AuditService audit;
    private final AppProperties props;

    // Suggested human actions per indicator code
    private static final Map<String, String> ACTIONS = Map.ofEntries(
        Map.entry("WARRANTY_EXPIRED", "Confirm the warranty end date and check whether a goodwill/extended policy applies."),
        Map.entry("WARRANTY_NOT_STARTED", "Verify the activation/start date with the dealer or manufacturer."),
        Map.entry("NO_WARRANTY_RECORD", "Request the warranty card and verify the serial number with the manufacturer."),
        Map.entry("DAMAGE_BEFORE_PURCHASE", "Ask the customer to clarify the damage and purchase dates and supply the original invoice."),
        Map.entry("PURCHASE_DATE_MISMATCH", "Compare the invoice with the warranty register to find which purchase date is correct."),
        Map.entry("WARRANTY_OWNER_MISMATCH", "Check for a documented ownership transfer or resale."),
        Map.entry("DUPLICATE_SERIAL", "Review the previous claims on this serial number and compare the failure descriptions."),
        Map.entry("SUSPICIOUS_SERIAL", "Inspect the unit label/photo to confirm the real serial number."),
        Map.entry("FREQUENT_CLAIMANT", "Review the customer's claim history for legitimate repeated failures (e.g. a known product defect)."),
        Map.entry("SHARED_CONTACT", "Check whether the shared phone/address has a legitimate explanation (family, business, dealer)."),
        Map.entry("COORDINATED_CLAIMS", "Compare the linked claims and contact the service center for repair records."),
        Map.entry("AMOUNT_ANOMALY", "Request an itemised repair estimate and compare it with similar claims."),
        Map.entry("SERVICE_CENTER_PATTERN", "Audit the service center's recent repair records."),
        Map.entry("DUPLICATE_DOCUMENT", "Open both claims and verify which one the document legitimately belongs to."),
        Map.entry("DUPLICATE_INVOICE", "Verify the invoice number with the issuing retailer."),
        Map.entry("REUSED_PHOTO", "Request fresh photographs of the unit with its serial label visible."),
        Map.entry("DOCUMENT_TAMPER_SIGNAL", "Request the original document directly from the retailer."),
        Map.entry("INVOICE_MISMATCH", "Verify the extracted invoice fields manually and correct the OCR values."),
        Map.entry("MISSING_DOCUMENTS", "Ask the customer for the missing documents."),
        Map.entry("FUTURE_DATE", "Correct the data-entry error with the customer."),
        Map.entry("DAMAGE_AFTER_CLAIM", "Correct the data-entry error with the customer."));

    public RiskCategory categorize(int score) {
        return score < 25 ? RiskCategory.LOW : score < 50 ? RiskCategory.MEDIUM : score < 75 ? RiskCategory.HIGH : RiskCategory.CRITICAL;
    }

    @Transactional
    public ClaimAnalysis analyze(Claim claim) {
        List<ClaimDocument> docs = docRepo.findByClaimIdOrderByIdAsc(claim.getId());
        List<Draft> drafts = engine.evaluate(claim, docs);
        int score = Math.min(100, drafts.stream().mapToInt(Draft::weight).sum());
        RiskCategory category = categorize(score);
        int confidence = confidence(claim, docs);

        ClaimAnalysis a = new ClaimAnalysis();
        a.setClaim(claim);
        a.setRiskScore(score);
        a.setRiskCategory(category);
        a.setConfidence(confidence);
        a.setSummary(String.format("Risk score %d/100 (%s). %d indicator(s) detected%s. Indicators require evidence verification and do not establish fraud.",
                score, category, drafts.size(), drafts.isEmpty() ? "" : ": " + drafts.stream().map(Draft::title).collect(Collectors.joining("; "))));
        a.setRecommendations(recommendations(drafts));
        a.setLimitations(String.join("\n", limitations(claim, docs)));
        analysisRepo.save(a);

        indicatorRepo.deleteByClaimId(claim.getId());     // keep only the latest indicator set; analysis rows keep history
        for (Draft d : drafts) {
            FraudIndicator fi = new FraudIndicator();
            fi.setClaim(claim); fi.setAnalysis(a); fi.setCode(d.code()); fi.setTitle(d.title());
            fi.setSeverity(d.severity()); fi.setWeight(d.weight()); fi.setEvidence(d.evidence());
            indicatorRepo.save(fi);
        }

        Integer previous = claim.getRiskScore();
        claim.setRiskScore(score);
        claim.setRiskCategory(category);
        routeStatus(claim, docs, score);
        claim.setUpdatedAt(Instant.now());
        claimRepo.save(claim);

        history.record(claim, "AI_ANALYSIS", "Risk score " + score + " (" + category + "), " + drafts.size() + " indicator(s), confidence " + confidence + "%");
        audit.log("FRAUD_ANALYSIS", "Claim", claim.getId(), "score=" + score);
        alerts(claim, drafts, score, previous);
        return a;
    }

    /** Moves the claim to the right queue. Never to Approved/Rejected - those need a human. */
    private void routeStatus(Claim c, List<ClaimDocument> docs, int score) {
        ClaimStatus s = c.getStatus();
        boolean open = s == ClaimStatus.SUBMITTED || s == ClaimStatus.DOCUMENTS_PENDING || s == ClaimStatus.UNDER_REVIEW;
        if (!open) return;
        if (docs.isEmpty()) c.setStatus(ClaimStatus.DOCUMENTS_PENDING);
        else if (s == ClaimStatus.DOCUMENTS_PENDING || s == ClaimStatus.SUBMITTED) c.setStatus(ClaimStatus.UNDER_REVIEW);
        if (score >= props.getFraud().getHighRiskThreshold()) c.setStatus(ClaimStatus.INVESTIGATION_REQUIRED);
    }

    private void alerts(Claim c, List<Draft> drafts, int score, Integer previous) {
        String link = "/claims/" + c.getId();
        boolean wasHigh = previous != null && previous >= props.getFraud().getHighRiskThreshold();
        if (score >= props.getFraud().getHighRiskThreshold() && !wasHigh)
            notifications.notifyRoles("HIGH_RISK_CLAIM", "Claim " + c.getClaimNumber() + " scored " + score + "/100 and needs investigation", link, Role.INVESTIGATOR, Role.MANAGER);
        if (drafts.stream().anyMatch(d -> d.code().startsWith("DUPLICATE") || d.code().equals("REUSED_PHOTO")) && previous == null)
            notifications.notifyRoles("DUPLICATE_DETECTED", "Possible duplicate detected on claim " + c.getClaimNumber(), link, Role.INVESTIGATOR, Role.CLAIMS_OFFICER);
        if (drafts.stream().anyMatch(d -> d.code().equals("MISSING_DOCUMENTS")) && previous == null)
            notifications.notifyRoles("MISSING_DOCUMENTS", "Claim " + c.getClaimNumber() + " is missing required documents", link, Role.CLAIMS_OFFICER);
    }

    /** Confidence reflects how much data the analysis actually had, not how "sure" the model feels. */
    private int confidence(Claim c, List<ClaimDocument> docs) {
        int conf = 40;
        if (c.getWarranty() != null) conf += 20;
        if (docs.stream().anyMatch(d -> d.getExtractedText() != null && !d.getExtractedText().isBlank())) conf += 15;
        if (!docs.isEmpty()) conf += 10;
        if (!claimRepo.findByCustomerIdAndIdNot(c.getCustomer().getId(), c.getId()).isEmpty() || !claimRepo.findBySerialNumberIgnoreCaseAndIdNot(c.getSerialNumber(), c.getId()).isEmpty()) conf += 10;
        return Math.min(95, conf);
    }

    private List<String> limitations(Claim c, List<ClaimDocument> docs) {
        List<String> l = new ArrayList<>();
        if (docs.isEmpty()) l.add("No documents have been analysed yet, so document-based checks were not performed.");
        if (docs.stream().anyMatch(d -> "UNAVAILABLE".equals(d.getOcrStatus()))) l.add("OCR was unavailable for at least one document (Tesseract not installed); its text could not be read.");
        if (c.getWarranty() == null) l.add("No warranty record was found, so coverage-based checks could not run.");
        if (c.getProduct() == null || claimRepo.amountsForCategory(c.getProduct().getCategory(), c.getId()).size() < 3) l.add("Fewer than 3 historical claims exist for this product category, so amount comparison was not possible.");
        l.add("Rules compare against data in this system only; claims handled elsewhere are not visible.");
        l.add("Indicators are signals for human review, not proof of fraud. OCR and image checks can produce false positives.");
        return l;
    }

    private String recommendations(List<Draft> drafts) {
        if (drafts.isEmpty()) return "No indicators detected. Proceed with the standard claim review process.";
        LinkedHashSet<String> steps = new LinkedHashSet<>();
        drafts.stream().sorted(Comparator.comparingInt(Draft::weight).reversed()).forEach(d -> steps.add(ACTIONS.getOrDefault(d.code(), "Review the evidence for " + d.title() + ".")));
        steps.add("Record findings and have an authorised manager approve the final decision.");
        return String.join("\n", steps);
    }

    public Optional<ClaimAnalysis> latest(Long claimId) { return analysisRepo.findTopByClaimIdOrderByIdDesc(claimId); }
}
