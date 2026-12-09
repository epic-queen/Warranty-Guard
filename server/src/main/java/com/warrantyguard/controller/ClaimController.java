package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.repository.ClaimAnalysisRepository;
import com.warrantyguard.repository.FraudIndicatorRepository;
import com.warrantyguard.service.*;
import com.warrantyguard.service.ClaimSpecs.ClaimFilter;
import com.warrantyguard.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/claims")
@RequiredArgsConstructor
public class ClaimController {
    private static final String STAFF = "hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')";
    private static final Set<String> SORTABLE = Set.of("id", "claimDate", "riskScore", "claimAmount", "status", "claimNumber");

    private final ClaimService claims;
    private final FraudAnalysisService fraud;
    private final DocumentService documents;
    private final ClaimAnalysisRepository analyses;
    private final FraudIndicatorRepository indicators;

    @GetMapping
    public Page<?> list(@RequestParam(required = false) ClaimStatus status, @RequestParam(required = false) RiskCategory risk,
                        @RequestParam(required = false) String q,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        @RequestParam(required = false) String category, @RequestParam(required = false) String region,
                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                        @RequestParam(defaultValue = "claimDate") String sort, @RequestParam(defaultValue = "desc") String dir) {
        User u = CurrentUser.get();
        String sortBy = SORTABLE.contains(sort) ? sort : "claimDate";                       // whitelist: sort can never be injected
        Sort s = Sort.by("asc".equalsIgnoreCase(dir) ? Sort.Direction.ASC : Sort.Direction.DESC, sortBy);
        Page<Claim> result = claims.list(new ClaimFilter(status, risk, q, from, to, category, region, null), PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), s), u);
        if (u.getRole() == Role.CUSTOMER) return result.map(claims::customerView);   // customers never receive risk data
        return result;
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Object create(@Valid @RequestBody ClaimRequest r) {
        User u = CurrentUser.get();
        Claim c = claims.create(r, u);
        return u.getRole() == Role.CUSTOMER ? claims.customerView(c) : c;
    }

    /** One call that feeds the whole claim detail screen. Customers get a reduced view without any fraud data. */
    @GetMapping("/{id}/overview")
    public Map<String, Object> overview(@PathVariable Long id) {
        User u = CurrentUser.get();
        Claim c = claims.getAuthorized(id, u);
        Map<String, Object> m = new LinkedHashMap<>();
        if (u.getRole() == Role.CUSTOMER) {
            m.put("claim", claims.customerView(c));
            m.put("documents", documents.forClaim(id).stream().map(d -> Map.of("id", d.getId(), "docType", d.getDocType(), "originalFilename", String.valueOf(d.getOriginalFilename()), "createdAt", d.getCreatedAt())).toList());
            return m;
        }
        m.put("claim", c);
        m.put("analysis", analyses.findTopByClaimIdOrderByIdDesc(id).orElse(null));
        m.put("indicators", indicators.findByClaimIdOrderByWeightDesc(id));
        m.put("documents", documents.forClaim(id));
        m.put("history", claims.history(id));
        return m;
    }

    @PreAuthorize(STAFF)
    @PutMapping("/{id}/status")
    public Claim status(@PathVariable Long id, @Valid @RequestBody StatusRequest r) { return claims.updateStatus(id, r, CurrentUser.get()); }

    @PreAuthorize(STAFF)
    @PostMapping("/{id}/analyze")
    public ClaimAnalysis analyze(@PathVariable Long id) { return fraud.analyze(claims.getAuthorized(id, CurrentUser.get())); }
}
