package com.warrantyguard.controller;

import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.service.ClaimSpecs.ClaimFilter;
import com.warrantyguard.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')")
public class DashboardController {
    private final DashboardService dashboard;

    @GetMapping
    public Map<String, Object> get(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(required = false) String category, @RequestParam(required = false) String region,
                                   @RequestParam(required = false) ClaimStatus status, @RequestParam(required = false) RiskCategory risk) {
        return dashboard.build(new ClaimFilter(status, risk, null, from, to, category, region, null));
    }

    @GetMapping("/filters")
    public Map<String, Object> filters() { return dashboard.filters(); }
}
