package com.warrantyguard.service;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Builds dynamic WHERE clauses for the claims list, exports and dashboard from optional filters. */
public final class ClaimSpecs {
    private ClaimSpecs() {}

    public record ClaimFilter(ClaimStatus status, RiskCategory risk, String q, LocalDate from, LocalDate to,
                              String category, String region, Long customerId) {}

    public static Specification<Claim> of(ClaimFilter f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            Join<Claim, Customer> cust = root.join("customer", JoinType.INNER);
            Join<Claim, Product> prod = root.join("product", JoinType.LEFT);
            if (f.status() != null) ps.add(cb.equal(root.get("status"), f.status()));
            if (f.risk() != null) ps.add(cb.equal(root.get("riskCategory"), f.risk()));
            if (f.from() != null) ps.add(cb.greaterThanOrEqualTo(root.get("claimDate"), f.from()));
            if (f.to() != null) ps.add(cb.lessThanOrEqualTo(root.get("claimDate"), f.to()));
            if (f.category() != null && !f.category().isBlank()) ps.add(cb.equal(prod.get("category"), f.category()));
            if (f.region() != null && !f.region().isBlank()) ps.add(cb.equal(cust.get("region"), f.region()));
            if (f.customerId() != null) ps.add(cb.equal(cust.get("id"), f.customerId()));
            if (f.q() != null && !f.q().isBlank()) {
                String like = "%" + f.q().trim().toLowerCase() + "%";   // bound as a parameter: no SQL injection
                ps.add(cb.or(cb.like(cb.lower(root.get("claimNumber")), like), cb.like(cb.lower(root.get("serialNumber")), like), cb.like(cb.lower(cust.get("name")), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }
}
