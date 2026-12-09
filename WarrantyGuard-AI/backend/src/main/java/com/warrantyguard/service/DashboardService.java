package com.warrantyguard.service;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.config.AppProperties;
import com.warrantyguard.repository.*;
import com.warrantyguard.service.ClaimSpecs.ClaimFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Aggregates metrics and chart series for the analytics dashboard from the (filtered) claim set. */
@Service
@RequiredArgsConstructor
public class DashboardService {
    public record Point(String label, long value) {}

    private final ClaimRepository claims;
    private final FraudIndicatorRepository indicators;
    private final InvestigationCaseRepository cases;
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final AppProperties props;

    public Map<String, Object> filters() {
        return Map.of("categories", products.distinctCategories(), "regions", customers.distinctRegions());
    }

    public Map<String, Object> build(ClaimFilter f) {
        List<Claim> list = claims.findAll(ClaimSpecs.of(f));
        Set<Long> ids = list.stream().map(Claim::getId).collect(Collectors.toSet());
        int high = props.getFraud().getHighRiskThreshold();

        // Claims that have a duplicate-type indicator (serial, document, invoice or photo)
        Set<Long> dupIds = ids.isEmpty() ? Set.of() : indicators.findByClaimIdIn(ids).stream()
                .filter(i -> i.getCode().startsWith("DUPLICATE") || i.getCode().equals("REUSED_PHOTO")).map(i -> i.getClaim().getId()).collect(Collectors.toSet());
        List<InvestigationCase> caseList = cases.findAllByOrderByIdDesc().stream().filter(c -> ids.contains(c.getClaim().getId())).toList();

        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalClaims", list.size());
        metrics.put("claimsUnderReview", list.stream().filter(c -> c.getStatus() == ClaimStatus.UNDER_REVIEW || c.getStatus() == ClaimStatus.INVESTIGATION_REQUIRED).count());
        metrics.put("highRiskClaims", list.stream().filter(c -> c.getRiskScore() != null && c.getRiskScore() >= high).count());
        metrics.put("duplicateClaims", dupIds.size());
        metrics.put("investigationsOpen", caseList.stream().filter(c -> c.getStatus() != CaseStatus.CLOSED).count());
        metrics.put("approvedClaims", list.stream().filter(c -> c.getStatus() == ClaimStatus.APPROVED).count());
        metrics.put("rejectedClaims", list.stream().filter(c -> c.getStatus() == ClaimStatus.REJECTED).count());
        OptionalDouble avg = caseList.stream().filter(c -> c.getClosedAt() != null).mapToDouble(c -> Duration.between(c.getCreatedAt(), c.getClosedAt()).toHours() / 24.0).average();
        metrics.put("avgInvestigationDays", avg.isPresent() ? Math.round(avg.getAsDouble() * 10) / 10.0 : null);
        m.put("metrics", metrics);

        m.put("claimsByMonth", byMonth(list));
        m.put("riskDistribution", Arrays.stream(RiskCategory.values()).map(r -> new Point(r.name(), list.stream().filter(c -> c.getRiskCategory() == r).count())).toList());
        m.put("claimsByCategory", group(list, c -> c.getProduct() == null ? "Unknown" : c.getProduct().getCategory()));
        m.put("claimsByRegion", group(list, c -> c.getCustomer().getRegion() == null ? "Unknown" : c.getCustomer().getRegion()));
        m.put("duplicateTrend", byMonth(list.stream().filter(c -> dupIds.contains(c.getId())).toList()));
        m.put("investigationStatus", Arrays.stream(CaseStatus.values()).map(s -> new Point(s.name(), caseList.stream().filter(c -> c.getStatus() == s).count())).toList());
        m.put("highRiskCustomers", topRisk(list, c -> "#" + c.getCustomer().getId() + " " + c.getCustomer().getName(), high));
        m.put("highRiskProducts", topRisk(list, c -> c.getProduct() == null ? "Unknown" : c.getProduct().getName(), high));
        m.put("investigatorPerformance", performance(caseList));
        return m;
    }

    private List<Point> byMonth(List<Claim> list) {
        TreeMap<YearMonth, Long> t = new TreeMap<>(list.stream().collect(Collectors.groupingBy(c -> YearMonth.from(c.getClaimDate()), Collectors.counting())));
        return t.entrySet().stream().map(e -> new Point(e.getKey().toString(), e.getValue())).toList();
    }

    private List<Point> group(List<Claim> list, Function<Claim, String> key) {
        return list.stream().collect(Collectors.groupingBy(key, Collectors.counting())).entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).map(e -> new Point(e.getKey(), e.getValue())).toList();
    }

    /** Groups by key, counts high-risk claims and the average score; top 5 by high-risk count. */
    private List<Map<String, Object>> topRisk(List<Claim> list, Function<Claim, String> key, int high) {
        return list.stream().filter(c -> c.getRiskScore() != null).collect(Collectors.groupingBy(key)).entrySet().stream().map(e -> {
            long hi = e.getValue().stream().filter(c -> c.getRiskScore() >= high).count();
            double avg = e.getValue().stream().mapToInt(Claim::getRiskScore).average().orElse(0);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", e.getKey()); row.put("claims", e.getValue().size()); row.put("highRiskClaims", hi); row.put("avgScore", Math.round(avg));
            return row;
        }).filter(r -> (long) r.get("highRiskClaims") > 0).sorted((a, b) -> Long.compare((long) b.get("highRiskClaims"), (long) a.get("highRiskClaims"))).limit(5).collect(Collectors.toList());
    }

    private List<Map<String, Object>> performance(List<InvestigationCase> caseList) {
        return caseList.stream().filter(c -> c.getAssignedTo() != null).collect(Collectors.groupingBy(c -> c.getAssignedTo().getFullName())).entrySet().stream().map(e -> {
            List<InvestigationCase> cs = e.getValue();
            List<InvestigationCase> closed = cs.stream().filter(c -> c.getClosedAt() != null).toList();
            double avgDays = closed.stream().mapToDouble(c -> Duration.between(c.getCreatedAt(), c.getClosedAt()).toHours() / 24.0).average().orElse(0);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("investigator", e.getKey()); row.put("assigned", cs.size()); row.put("closed", closed.size()); row.put("avgDays", Math.round(avgDays * 10) / 10.0);
            return row;
        }).collect(Collectors.toList());
    }
}
