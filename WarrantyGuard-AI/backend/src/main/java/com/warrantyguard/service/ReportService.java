package com.warrantyguard.service;

import com.warrantyguard.entity.*;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.*;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;

/** Generates the downloadable PDF investigation report and the Excel claim export. */
@Service
@RequiredArgsConstructor
public class ReportService {
    private final ClaimRepository claims;
    private final ClaimDocumentRepository docs;
    private final ClaimAnalysisRepository analyses;
    private final FraudIndicatorRepository indicators;
    private final ClaimHistoryRepository historyRepo;
    private final InvestigationCaseRepository cases;
    private final InvestigationNoteRepository notes;
    private final InvestigationEvidenceRepository evidence;
    private final ApprovalRepository approvals;
    private final AuditService audit;

    public byte[] claimReport(Long claimId) throws IOException {
        Claim c = claims.findById(claimId).orElseThrow(() -> ApiException.notFound("Claim not found"));
        try (PdfBuilder p = new PdfBuilder()) {
            p.title("WarrantyGuard AI - Investigation Report");
            p.text("Generated " + Instant.now() + "   |   Claim " + c.getClaimNumber());

            p.heading("1. Claim and customer");
            p.text("Claim ID: " + c.getClaimNumber() + "   Status: " + c.getStatus() + "   Claim date: " + c.getClaimDate());
            p.text("Customer: " + c.getCustomer().getName() + " | " + nz(c.getCustomer().getEmail()) + " | " + nz(c.getCustomer().getPhone()));
            p.text("Address: " + nz(c.getCustomer().getAddress()) + ", " + nz(c.getCustomer().getCity()) + " " + nz(c.getCustomer().getPostalCode()));
            p.text("Failure: " + nz(c.getFailureDescription()));
            p.text("Claim amount: " + c.getClaimAmount() + "   Service center: " + nz(c.getServiceCenter()));

            p.heading("2. Product and warranty");
            p.text("Product: " + (c.getProduct() == null ? "unknown" : c.getProduct().getName() + " (" + c.getProduct().getCategory() + ")") + "   Serial: " + c.getSerialNumber());
            p.text("Purchase date: " + c.getPurchaseDate() + "   Damage date: " + c.getDamageDate());
            Warranty w = c.getWarranty();
            p.text(w == null ? "Warranty: no register record found" : "Warranty: " + w.getStartDate() + " to " + w.getEndDate() + " (" + nz(w.getCoverageType()) + ")");

            p.heading("3. Claim history (other claims by this customer)");
            List<Claim> others = claims.findByCustomerIdAndIdNot(c.getCustomer().getId(), c.getId());
            if (others.isEmpty()) p.text("No other claims on record.");
            others.forEach(o -> bulletSafe(p, o.getClaimNumber() + " | " + o.getClaimDate() + " | " + o.getStatus() + " | amount " + o.getClaimAmount()));

            p.heading("4. Documents analysed");
            List<ClaimDocument> ds = docs.findByClaimIdOrderByIdAsc(c.getId());
            if (ds.isEmpty()) p.text("No documents uploaded.");
            ds.forEach(d -> bulletSafe(p, d.getDocType() + ": " + d.getOriginalFilename() + " | OCR " + d.getOcrStatus() + " | invoice no " + nz(d.getExtractedInvoiceNumber()) + " | amount " + d.getExtractedAmount() + (d.isVerified() ? " | verified by investigator" : "") + " | SHA-256 " + d.getSha256().substring(0, 16) + "..."));

            p.heading("5. AI fraud risk score");
            ClaimAnalysis a = analyses.findTopByClaimIdOrderByIdDesc(c.getId()).orElse(null);
            if (a == null) p.text("Not analysed.");
            else { p.text("Score: " + a.getRiskScore() + "/100   Category: " + a.getRiskCategory() + "   Confidence: " + a.getConfidence() + "%"); p.text(a.getSummary()); }

            p.heading("6. Suspicious indicators and supporting evidence");
            List<FraudIndicator> inds = indicators.findByClaimIdOrderByWeightDesc(c.getId());
            if (inds.isEmpty()) p.text("None detected.");
            for (FraudIndicator i : inds) { bulletSafe(p, i.getTitle() + " [" + i.getSeverity() + ", +" + i.getWeight() + "]"); bulletSafe(p, "   Evidence: " + nz(i.getEvidence())); }
            if (a != null) { p.heading("Recommended actions"); for (String s : nz(a.getRecommendations()).split("\n")) bulletSafe(p, s); p.heading("Limitations of this analysis"); for (String s : nz(a.getLimitations()).split("\n")) bulletSafe(p, s); }

            p.heading("7. Investigation activities");
            historyRepo.findByClaimIdOrderByIdDesc(c.getId()).forEach(h -> bulletSafe(p, h.getCreatedAt() + " | " + h.getAction() + " | " + nz(h.getDetail()) + " | " + nz(h.getActor())));

            for (InvestigationCase ic : cases.findByClaimIdOrderByIdDesc(c.getId())) {
                p.heading("8. Case " + ic.getCaseNumber() + " (" + ic.getStatus() + ")");
                p.text("Assigned to: " + (ic.getAssignedTo() == null ? "unassigned" : ic.getAssignedTo().getFullName()) + "   Priority: " + ic.getPriority() + "   Due: " + ic.getDueDate());
                p.text("Investigator comments:");
                notes.findByInvestigationCaseIdOrderByIdAsc(ic.getId()).forEach(n -> bulletSafe(p, n.getAuthor().getFullName() + " (" + n.getCreatedAt() + "): " + n.getContent()));
                p.text("Evidence items:");
                evidence.findByInvestigationCaseIdOrderByIdAsc(ic.getId()).forEach(e -> bulletSafe(p, e.getDescription()));
                p.heading("9. Final findings and conclusion");
                p.text("Findings: " + nz(ic.getFindings()));
                p.text("Conclusion: " + nz(ic.getConclusion()));
                p.heading("10. Manager approval details");
                List<Approval> ap = approvals.findByInvestigationCaseIdOrderByIdDesc(ic.getId());
                if (ap.isEmpty()) p.text("No manager decision recorded yet.");
                ap.forEach(x -> bulletSafe(p, x.getDecision() + " by " + x.getManager().getFullName() + " on " + x.getCreatedAt() + " | " + nz(x.getComments())));
            }
            p.heading("Disclaimer");
            p.text("Risk indicators require evidence verification and do not establish fraud. Final decisions rest with authorised human investigators and managers.");
            audit.log("REPORT_GENERATED", "Claim", claimId, "PDF");
            return p.toBytes();
        }
    }

    private void bulletSafe(PdfBuilder p, String s) { try { p.bullet(s); } catch (IOException e) { throw new IllegalStateException(e); } }
    private String nz(String s) { return s == null ? "-" : s; }

    public byte[] claimsExcel(List<Claim> list) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Claims");
            String[] cols = {"Claim", "Customer", "Product", "Category", "Serial", "Claim date", "Amount", "Status", "Risk score", "Risk category", "Service center", "Region"};
            Row h = sh.createRow(0);
            CellStyle bold = wb.createCellStyle();
            Font f = wb.createFont(); f.setBold(true); bold.setFont(f);
            for (int i = 0; i < cols.length; i++) { Cell c = h.createCell(i); c.setCellValue(cols[i]); c.setCellStyle(bold); }
            int r = 1;
            for (Claim c : list) {
                Row row = sh.createRow(r++);
                row.createCell(0).setCellValue(c.getClaimNumber());
                row.createCell(1).setCellValue(c.getCustomer().getName());
                row.createCell(2).setCellValue(c.getProduct() == null ? "" : c.getProduct().getName());
                row.createCell(3).setCellValue(c.getProduct() == null ? "" : c.getProduct().getCategory());
                row.createCell(4).setCellValue(c.getSerialNumber());
                row.createCell(5).setCellValue(String.valueOf(c.getClaimDate()));
                if (c.getClaimAmount() != null) row.createCell(6).setCellValue(c.getClaimAmount().doubleValue());
                row.createCell(7).setCellValue(c.getStatus().name());
                if (c.getRiskScore() != null) row.createCell(8).setCellValue(c.getRiskScore());
                row.createCell(9).setCellValue(c.getRiskCategory() == null ? "" : c.getRiskCategory().name());
                row.createCell(10).setCellValue(c.getServiceCenter() == null ? "" : c.getServiceCenter());
                row.createCell(11).setCellValue(c.getCustomer().getRegion() == null ? "" : c.getCustomer().getRegion());
            }
            for (int i = 0; i < cols.length; i++) sh.autoSizeColumn(i);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
