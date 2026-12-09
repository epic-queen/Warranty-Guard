package com.warrantyguard.controller;

import com.warrantyguard.entity.Claim;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.repository.ClaimRepository;
import com.warrantyguard.service.*;
import com.warrantyguard.service.ClaimSpecs.ClaimFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')")
public class ReportController {
    private final ReportService reports;
    private final ClaimRepository claimRepo;
    private final InvestigationService investigations;

    @GetMapping("/claims/{id}/pdf")
    public ResponseEntity<byte[]> claimPdf(@PathVariable Long id) throws IOException {
        byte[] pdf = reports.claimReport(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("claim-" + id + "-report.pdf").build().toString()).body(pdf);
    }

    @GetMapping("/cases/{id}/pdf")
    public ResponseEntity<byte[]> casePdf(@PathVariable Long id) throws IOException {
        Long claimId = investigations.get(id).getClaim().getId();
        byte[] pdf = reports.claimReport(claimId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("case-" + id + "-report.pdf").build().toString()).body(pdf);
    }

    @GetMapping("/claims.xlsx")
    public ResponseEntity<byte[]> claimsExcel(@RequestParam(required = false) ClaimStatus status, @RequestParam(required = false) RiskCategory risk,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) String category, @RequestParam(required = false) String region) throws IOException {
        List<Claim> list = claimRepo.findAll(ClaimSpecs.of(new ClaimFilter(status, risk, q, from, to, category, region, null)), Sort.by(Sort.Direction.DESC, "claimDate"));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("claims.xlsx").build().toString()).body(reports.claimsExcel(list));
    }
}
