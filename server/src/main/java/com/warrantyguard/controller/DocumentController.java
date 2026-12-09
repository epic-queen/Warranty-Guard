package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.DocVerifyRequest;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.service.*;
import com.warrantyguard.util.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class DocumentController {
    private final ClaimService claims;
    private final DocumentService documents;
    private final FraudAnalysisService fraud;

    /** Upload then immediately re-run the analysis so the score reflects the new document. */
    @PostMapping(value = "/api/claims/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Object upload(@PathVariable Long id, @RequestParam DocType docType, @RequestParam("file") MultipartFile file) throws IOException {
        User u = CurrentUser.get();
        Claim claim = claims.getAuthorized(id, u);               // customers can only upload to their own claims
        ClaimDocument d = documents.upload(claim, docType, file);
        fraud.analyze(claim);
        if (u.getRole() == Role.CUSTOMER) return Map.of("id", d.getId(), "docType", d.getDocType(), "originalFilename", d.getOriginalFilename());
        return d;
    }

    @GetMapping("/api/documents/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        ClaimDocument d = documents.get(id);
        claims.getAuthorized(d.getClaim().getId(), CurrentUser.get());   // same access rule as the claim itself
        MediaType type = d.getOriginalFilename() != null && d.getOriginalFilename().toLowerCase().endsWith(".pdf") ? MediaType.APPLICATION_PDF
                : d.getOriginalFilename() != null && d.getOriginalFilename().toLowerCase().endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(d.getOriginalFilename() == null ? "document" : d.getOriginalFilename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(documents.load(d));
    }

    @PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')")
    @PutMapping("/api/documents/{id}/verify")
    public ClaimDocument verify(@PathVariable Long id, @RequestBody DocVerifyRequest r) {
        ClaimDocument d = documents.verify(id, r);
        fraud.analyze(d.getClaim());                               // corrected values may change the score
        return d;
    }
}
