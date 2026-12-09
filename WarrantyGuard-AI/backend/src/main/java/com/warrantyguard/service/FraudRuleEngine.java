package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.DocType;
import com.warrantyguard.entity.Enums.Severity;
import com.warrantyguard.repository.ClaimDocumentRepository;
import com.warrantyguard.repository.ClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Explainable, configurable rule engine. Every rule that fires returns a Draft with a code, a weight and the exact
 * evidence (record numbers, dates, counts) that caused it. Nothing here accuses anyone: rules only raise indicators.
 */
@Component
@RequiredArgsConstructor
public class FraudRuleEngine {
    /** A detected indicator before it is persisted. */
    public record Draft(String code, String title, Severity severity, int weight, String evidence) {}

    private static final Pattern PLACEHOLDER_SERIAL = Pattern.compile("(?i).*(test|null|n/?a|none|unknown|xxxx|0000|1234567).*");
    private final ClaimRepository claims;
    private final ClaimDocumentRepository docs;
    private final ImageForensics forensics;
    private final AppProperties props;

    public List<Draft> evaluate(Claim c, List<ClaimDocument> myDocs) {
        List<Draft> out = new ArrayList<>();
        warrantyRules(c, out);
        dateRules(c, out);
        serialRules(c, out);
        customerRules(c, out);
        amountRule(c, out);
        serviceCenterRule(c, out);
        documentRules(c, myDocs, out);
        return out;
    }

    // ---- helpers -------------------------------------------------------------------------------------------
    private int weight(String code, int def) { return props.getFraud().getWeights().getOrDefault(code, def); }

    private void add(List<Draft> out, String code, String title, int defaultWeight, String evidence) {
        int w = weight(code, defaultWeight);
        out.add(new Draft(code, title, w >= 30 ? Severity.HIGH : w >= 18 ? Severity.MEDIUM : Severity.LOW, w, evidence));
    }

    private String brief(Claim x) { return x.getClaimNumber() + " (" + x.getStatus() + ", " + x.getClaimDate() + ")"; }

    private String list(Collection<Claim> cs) {
        return cs.stream().limit(5).map(this::brief).collect(Collectors.joining("; ")) + (cs.size() > 5 ? " ... +" + (cs.size() - 5) + " more" : "");
    }

    // ---- rule groups ---------------------------------------------------------------------------------------
    private void warrantyRules(Claim c, List<Draft> out) {
        Warranty w = c.getWarranty();
        if (w == null) {
            add(out, "NO_WARRANTY_RECORD", "Serial number not found in warranty register", 20,
                "Serial '" + c.getSerialNumber() + "' has no matching row in the warranties table, so coverage could not be verified.");
            return;
        }
        if (c.getClaimDate().isAfter(w.getEndDate()))
            add(out, "WARRANTY_EXPIRED", "Claim submitted after warranty expiry", 35,
                "Claim date " + c.getClaimDate() + " is " + ChronoUnit.DAYS.between(w.getEndDate(), c.getClaimDate()) + " day(s) after warranty end date " + w.getEndDate() + ".");
        if (c.getClaimDate().isBefore(w.getStartDate()))
            add(out, "WARRANTY_NOT_STARTED", "Claim submitted before warranty start", 25,
                "Claim date " + c.getClaimDate() + " is before warranty start date " + w.getStartDate() + ".");
        if (c.getPurchaseDate() != null && w.getPurchaseDate() != null && !c.getPurchaseDate().equals(w.getPurchaseDate()))
            add(out, "PURCHASE_DATE_MISMATCH", "Purchase date differs from warranty register", 20,
                "Claim states purchase date " + c.getPurchaseDate() + " but the warranty register holds " + w.getPurchaseDate() + ".");
        if (w.getCustomer() != null && !w.getCustomer().getId().equals(c.getCustomer().getId()))
            add(out, "WARRANTY_OWNER_MISMATCH", "Warranty registered to a different customer", 20,
                "Warranty for serial " + w.getSerialNumber() + " is registered to customer #" + w.getCustomer().getId() + ", but the claim is from customer #" + c.getCustomer().getId() + " (could be a legitimate transfer).");
    }

    private void dateRules(Claim c, List<Draft> out) {
        LocalDate today = LocalDate.now();
        if (c.getDamageDate() != null && c.getPurchaseDate() != null && c.getDamageDate().isBefore(c.getPurchaseDate()))
            add(out, "DAMAGE_BEFORE_PURCHASE", "Damage date is before purchase date", 30,
                "Damage date " + c.getDamageDate() + " precedes purchase date " + c.getPurchaseDate() + ".");
        List<String> future = new ArrayList<>();
        if (c.getDamageDate() != null && c.getDamageDate().isAfter(today)) future.add("damage date " + c.getDamageDate());
        if (c.getPurchaseDate() != null && c.getPurchaseDate().isAfter(today)) future.add("purchase date " + c.getPurchaseDate());
        if (c.getClaimDate().isAfter(today)) future.add("claim date " + c.getClaimDate());
        if (!future.isEmpty()) add(out, "FUTURE_DATE", "Date in the future", 25, "Future-dated fields: " + String.join(", ", future) + ".");
        if (c.getDamageDate() != null && c.getDamageDate().isAfter(c.getClaimDate()))
            add(out, "DAMAGE_AFTER_CLAIM", "Damage date is after claim date", 25,
                "Damage date " + c.getDamageDate() + " is after claim date " + c.getClaimDate() + ".");
    }

    private void serialRules(Claim c, List<Draft> out) {
        String s = c.getSerialNumber().trim();
        boolean allSame = s.length() > 1 && s.chars().distinct().count() == 1;
        if (s.length() < 6 || allSame || PLACEHOLDER_SERIAL.matcher(s).matches())
            add(out, "SUSPICIOUS_SERIAL", "Serial number looks malformed or like a placeholder", 15,
                "Serial '" + s + "' is very short, repetitive or contains placeholder text.");
        List<Claim> others = claims.findBySerialNumberIgnoreCaseAndIdNot(s, c.getId());
        if (!others.isEmpty())
            add(out, "DUPLICATE_SERIAL", "Serial number associated with multiple claims", 30,
                "Serial '" + s + "' also appears on " + others.size() + " other claim(s): " + list(others) + ".");
    }

    private void customerRules(Claim c, List<Draft> out) {
        AppProperties.Fraud f = props.getFraud();
        Customer cust = c.getCustomer();
        LocalDate since = c.getClaimDate().minusDays(f.getFrequencyWindowDays());
        List<Claim> recent = claims.findByCustomerIdAndClaimDateGreaterThanEqualAndIdNot(cust.getId(), since, c.getId());
        if (recent.size() + 1 >= f.getFrequencyThreshold())
            add(out, "FREQUENT_CLAIMANT", "Unusual claim frequency for this customer", 20,
                "Customer #" + cust.getId() + " has " + (recent.size() + 1) + " claims in the last " + f.getFrequencyWindowDays() + " days (threshold " + f.getFrequencyThreshold() + "). Others: " + list(recent) + ".");

        String phone = cust.getPhone() == null ? "" : cust.getPhone().trim();
        String addr = cust.getAddress() == null ? "" : cust.getAddress().trim();
        List<Claim> shared = claims.findSharedContact(cust.getId(), phone, addr);
        if (!shared.isEmpty()) {
            long distinct = shared.stream().map(x -> x.getCustomer().getId()).distinct().count();
            add(out, "SHARED_CONTACT", "Phone number or address shared with other customers' claims", 20,
                "Same phone/address appears on claims of " + distinct + " other customer record(s): " + list(shared) + ".");
        }

        String postal = cust.getPostalCode();
        if (postal != null && !postal.isBlank() && c.getServiceCenter() != null && !c.getServiceCenter().isBlank()) {
            List<Claim> area = claims.findByPostalSince(postal, c.getClaimDate().minusDays(f.getCoordinatedWindowDays()), c.getId()).stream()
                    .filter(x -> c.getServiceCenter().equalsIgnoreCase(x.getServiceCenter())).toList();
            long customers = distinctCustomers(area, cust.getId());
            if (area.size() + 1 >= f.getCoordinatedMinClaims() && customers >= 2)
                add(out, "COORDINATED_CLAIMS", "Possible coordinated claims (same area and service center)", 20,
                    (area.size() + 1) + " claims from postal code " + postal + " at service center '" + c.getServiceCenter() + "' within " + f.getCoordinatedWindowDays() + " days, across " + customers + " customers: " + list(area) + ".");
        }
    }

    private long distinctCustomers(List<Claim> area, Long self) {
        Set<Long> ids = new HashSet<>();
        ids.add(self);
        area.forEach(x -> ids.add(x.getCustomer().getId()));
        return ids.size();
    }

    private void amountRule(Claim c, List<Draft> out) {
        if (c.getProduct() == null || c.getClaimAmount() == null) return;
        List<BigDecimal> samples = claims.amountsForCategory(c.getProduct().getCategory(), c.getId());
        if (samples.size() < 3) return;   // not enough history to say anything meaningful
        double mean = samples.stream().mapToDouble(BigDecimal::doubleValue).average().orElse(0);
        double sd = Math.sqrt(samples.stream().mapToDouble(b -> Math.pow(b.doubleValue() - mean, 2)).average().orElse(0));
        double amount = c.getClaimAmount().doubleValue();
        double limit = sd > 0 ? mean + props.getFraud().getAmountStdDevFactor() * sd : mean * 1.5;
        if (amount > limit)
            add(out, "AMOUNT_ANOMALY", "Claim amount unusually high vs. history", 15,
                String.format(Locale.ROOT, "Claim amount %.2f exceeds the threshold %.2f (category '%s': mean %.2f, std-dev %.2f, n=%d).",
                        amount, limit, c.getProduct().getCategory(), mean, sd, samples.size()));
    }

    private void serviceCenterRule(Claim c, List<Draft> out) {
        if (c.getServiceCenter() == null || c.getServiceCenter().isBlank()) return;
        List<Claim> recent = claims.findByServiceCenterIgnoreCaseAndClaimDateGreaterThanEqualAndIdNot(c.getServiceCenter(), c.getClaimDate().minusDays(30), c.getId());
        int threshold = props.getFraud().getServiceCenterThreshold();
        if (recent.size() + 1 >= threshold)
            add(out, "SERVICE_CENTER_PATTERN", "High claim volume at one service center", 15,
                "Service center '" + c.getServiceCenter() + "' handled " + (recent.size() + 1) + " claims in 30 days (threshold " + threshold + ").");
    }

    private void documentRules(Claim c, List<ClaimDocument> mine, List<Draft> out) {
        List<String> dupFiles = new ArrayList<>(), dupInvoices = new ArrayList<>(), photos = new ArrayList<>(), tamper = new ArrayList<>(), mismatch = new ArrayList<>();
        for (ClaimDocument d : mine) {
            for (ClaimDocument o : docs.findBySha256AndClaimIdNot(d.getSha256(), c.getId()))
                dupFiles.add("'" + d.getOriginalFilename() + "' is byte-identical to a document on claim " + o.getClaim().getClaimNumber());
            if (d.getExtractedInvoiceNumber() != null)
                for (ClaimDocument o : docs.findByExtractedInvoiceNumberIgnoreCaseAndClaimIdNot(d.getExtractedInvoiceNumber(), c.getId()))
                    dupInvoices.add("Invoice no. " + d.getExtractedInvoiceNumber() + " also used on claim " + o.getClaim().getClaimNumber());
            if (d.getImageHash() != null)
                for (ClaimDocument o : docs.findByImageHashIsNotNullAndClaimIdNot(c.getId())) {
                    int dist = forensics.hamming(d.getImageHash(), o.getImageHash());
                    if (dist <= props.getFraud().getPhotoHashDistance()) { photos.add("'" + d.getOriginalFilename() + "' looks like an image on claim " + o.getClaim().getClaimNumber() + " (hash distance " + dist + "/64)"); break; }
                }
            if (d.getTamperNote() != null) tamper.add("'" + d.getOriginalFilename() + "': " + d.getTamperNote());
            if (d.getDocType() == DocType.INVOICE || d.getDocType() == DocType.RECEIPT) {
                if (d.getExtractedInvoiceDate() != null && c.getPurchaseDate() != null && !d.getExtractedInvoiceDate().equals(c.getPurchaseDate()))
                    mismatch.add("Invoice date " + d.getExtractedInvoiceDate() + " differs from claimed purchase date " + c.getPurchaseDate() + " in '" + d.getOriginalFilename() + "'");
            }
            if (d.getDocType() == DocType.REPAIR_BILL && d.getExtractedAmount() != null && c.getClaimAmount() != null && c.getClaimAmount().signum() > 0) {
                double diff = Math.abs(d.getExtractedAmount().doubleValue() - c.getClaimAmount().doubleValue()) / c.getClaimAmount().doubleValue();
                if (diff > 0.10) mismatch.add("Repair bill total " + d.getExtractedAmount() + " differs by " + Math.round(diff * 100) + "% from claimed amount " + c.getClaimAmount());
            }
        }
        if (!dupFiles.isEmpty()) add(out, "DUPLICATE_DOCUMENT", "Identical document used in another claim", 30, String.join(" | ", dupFiles));
        if (!dupInvoices.isEmpty()) add(out, "DUPLICATE_INVOICE", "Invoice number reused in another claim", 30, String.join(" | ", dupInvoices));
        if (!photos.isEmpty()) add(out, "REUSED_PHOTO", "Photograph appears in another claim", 25, String.join(" | ", photos));
        if (!tamper.isEmpty()) add(out, "DOCUMENT_TAMPER_SIGNAL", "Possible document modification signals", 20, String.join(" | ", tamper) + " (signals only; verify the original)");
        if (!mismatch.isEmpty()) add(out, "INVOICE_MISMATCH", "Document details differ from claim", 20, String.join(" | ", mismatch) + " (OCR can misread; verify manually)");

        // Missing documents: an invoice/receipt, a warranty certificate and at least one product photo are expected
        Set<DocType> have = mine.stream().map(ClaimDocument::getDocType).collect(Collectors.toSet());
        List<String> missing = new ArrayList<>();
        if (!have.contains(DocType.INVOICE) && !have.contains(DocType.RECEIPT)) missing.add("invoice or receipt");
        if (!have.contains(DocType.WARRANTY_CERTIFICATE)) missing.add("warranty certificate");
        if (!have.contains(DocType.PRODUCT_PHOTO)) missing.add("product photograph");
        if (!missing.isEmpty()) add(out, "MISSING_DOCUMENTS", "Required documents missing", 8, "Not yet provided: " + String.join(", ", missing) + ".");
    }
}
