package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.dto.Dtos.DocVerifyRequest;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.DocType;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.ClaimDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.*;

/** Secure upload + real document analysis (text layer, OCR, hashes, forensics, field extraction). */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {
    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "png", "jpg", "jpeg");
    private static final Set<DocType> INVOICE_LIKE = Set.of(DocType.INVOICE, DocType.RECEIPT, DocType.REPAIR_BILL);

    private final ClaimDocumentRepository repo;
    private final AppProperties props;
    private final OcrService ocr;
    private final ImageForensics forensics;
    private final InvoiceFieldExtractor extractor;
    private final AuditService audit;
    private final ClaimHistoryService history;

    @Transactional
    public ClaimDocument upload(Claim claim, DocType type, MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("File is empty");
        // Strip any path separators so a hostile filename can never influence where the file is written
        String original = Objects.requireNonNullElse(file.getOriginalFilename(), "file").replaceAll("[\\\\/]", "_");
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_EXT.contains(ext)) throw ApiException.badRequest("Only PDF, PNG and JPG files are allowed");
        byte[] bytes = file.getBytes();
        if (!magicBytesMatch(bytes, ext)) throw ApiException.badRequest("File content does not match its extension");

        Path dir = Paths.get(props.getStorage().getDir(), String.valueOf(claim.getId())).toAbsolutePath().normalize();
        Files.createDirectories(dir);
        Path target = dir.resolve(UUID.randomUUID() + "." + ext);   // random server-side name
        Files.write(target, bytes);

        ClaimDocument d = new ClaimDocument();
        d.setClaim(claim);
        d.setDocType(type);
        d.setOriginalFilename(original);
        d.setStoredPath(target.toString());
        d.setContentType(file.getContentType());
        d.setSizeBytes(bytes.length);
        d.setSha256(sha256(bytes));
        analyse(d, bytes, ext);
        repo.save(d);

        history.record(claim, "DOCUMENT_UPLOADED", type + ": " + original + " (OCR: " + d.getOcrStatus() + ")");
        audit.log("DOCUMENT_UPLOAD", "ClaimDocument", d.getId(), original);
        return d;
    }

    /** Core analysis: text extraction, OCR fallback, perceptual hash, tamper signals and invoice field parsing. */
    private void analyse(ClaimDocument d, byte[] bytes, String ext) {
        StringBuilder text = new StringBuilder();
        List<String> notes = new ArrayList<>();
        String ocrStatus = "NOT_REQUIRED";

        if (ext.equals("pdf")) {
            try (PDDocument pdf = Loader.loadPDF(bytes)) {
                text.append(new PDFTextStripper().getText(pdf));
                notes.addAll(forensics.pdfMetadataSignals(pdf));
                if (text.toString().isBlank()) {                 // no text layer = scanned PDF -> render pages and OCR them
                    ocrStatus = "UNAVAILABLE";
                    PDFRenderer renderer = new PDFRenderer(pdf);
                    for (int i = 0; i < Math.min(pdf.getNumberOfPages(), 3); i++) {
                        Optional<String> t = ocr.read(renderer.renderImageWithDPI(i, 200));
                        if (t.isPresent()) { text.append(t.get()).append('\n'); ocrStatus = "DONE"; }
                    }
                } else ocrStatus = "TEXT_LAYER";
            } catch (Exception e) {
                ocrStatus = "FAILED";
                notes.add("PDF could not be parsed (" + e.getClass().getSimpleName() + "); treat as unreadable");
            }
        } else {
            try {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
                if (img == null) { ocrStatus = "FAILED"; notes.add("Image could not be decoded"); }
                else {
                    d.setImageHash(forensics.dHash(img));
                    if (!ext.equals("png")) forensics.elaSignal(img).ifPresent(notes::add);
                    if (INVOICE_LIKE.contains(d.getDocType())) {      // OCR only makes sense for text documents, not product photos
                        Optional<String> t = ocr.read(img);
                        ocrStatus = t.isPresent() ? "DONE" : "UNAVAILABLE";
                        t.ifPresent(text::append);
                    }
                }
            } catch (Exception e) { ocrStatus = "FAILED"; notes.add("Image analysis failed: " + e.getClass().getSimpleName()); }
        }

        String all = text.length() > 50_000 ? text.substring(0, 50_000) : text.toString();
        d.setExtractedText(all);
        d.setOcrStatus(ocrStatus);
        if (INVOICE_LIKE.contains(d.getDocType()) && !all.isBlank()) {
            extractor.invoiceNumber(all).ifPresent(d::setExtractedInvoiceNumber);
            extractor.invoiceDate(all).ifPresent(d::setExtractedInvoiceDate);
            extractor.totalAmount(all).ifPresent(d::setExtractedAmount);
        }
        d.setTamperNote(notes.isEmpty() ? null : String.join("; ", notes));
    }

    private boolean magicBytesMatch(byte[] b, String ext) {
        if (b.length < 4) return false;
        return switch (ext) {
            case "pdf" -> b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F';
            case "png" -> (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
            default -> (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8;   // JPEG
        };
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public ClaimDocument get(Long id) { return repo.findById(id).orElseThrow(() -> ApiException.notFound("Document not found")); }

    public List<ClaimDocument> forClaim(Long claimId) { return repo.findByClaimIdOrderByIdAsc(claimId); }

    public Resource load(ClaimDocument d) {
        Path p = Paths.get(d.getStoredPath()).toAbsolutePath().normalize();
        Path root = Paths.get(props.getStorage().getDir()).toAbsolutePath().normalize();
        if (!p.startsWith(root) || !Files.exists(p)) throw ApiException.notFound("File not found on server");   // path-traversal guard
        return new FileSystemResource(p);
    }

    /** Investigator corrects what OCR got wrong; the document is marked verified. */
    @Transactional
    public ClaimDocument verify(Long id, DocVerifyRequest r) {
        ClaimDocument d = get(id);
        d.setExtractedInvoiceNumber(r.invoiceNumber() == null || r.invoiceNumber().isBlank() ? null : r.invoiceNumber().trim().toUpperCase());
        d.setExtractedInvoiceDate(r.invoiceDate());
        d.setExtractedAmount(r.amount());
        d.setVerified(true);
        repo.save(d);
        history.record(d.getClaim(), "DOCUMENT_VERIFIED", "Extracted fields confirmed/corrected for " + d.getOriginalFilename());
        audit.log("DOCUMENT_VERIFY", "ClaimDocument", id, "Manual verification of extracted data");
        return d;
    }
}
