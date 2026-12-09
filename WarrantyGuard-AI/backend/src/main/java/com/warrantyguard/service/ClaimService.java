package com.warrantyguard.service;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.*;
import com.warrantyguard.service.ClaimSpecs.ClaimFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class ClaimService {
    private static final String ALNUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // no 0/O/1/I to avoid reading mistakes

    private final ClaimRepository claims;
    private final CustomerRepository customers;
    private final ProductRepository products;
    private final WarrantyRepository warranties;
    private final UserRepository users;
    private final ClaimHistoryRepository historyRepo;
    private final ClaimHistoryService history;
    private final FraudAnalysisService fraud;
    private final NotificationService notifications;
    private final AuditService audit;

    /** Registers a claim, validates warranty coverage, then runs the first analysis automatically. */
    @Transactional
    public Claim create(ClaimRequest r, User actor) {
        boolean staff = actor.getRole() != Role.CUSTOMER;
        Customer customer;
        if (!staff) {
            customer = actor.getCustomer();
            if (customer == null) throw ApiException.badRequest("Your account is not linked to a customer record");
        } else {
            if (r.customerId() == null) throw ApiException.badRequest("customerId is required when registering a claim for a customer");
            customer = customers.findById(r.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
        }

        String serial = r.serialNumber().trim();
        Warranty w = warranties.findBySerialNumberIgnoreCase(serial).orElse(null);
        Claim c = new Claim();
        c.setClaimNumber(nextNumber());
        c.setCustomer(customer);
        c.setSerialNumber(serial);
        c.setWarranty(w);
        c.setProduct(w != null ? w.getProduct() : (r.productId() == null ? null : products.findById(r.productId()).orElse(null)));
        c.setPurchaseDate(r.purchaseDate() != null ? r.purchaseDate() : (w != null ? w.getPurchaseDate() : null));
        c.setDamageDate(r.damageDate());
        c.setClaimDate(staff && r.claimDate() != null ? r.claimDate() : LocalDate.now());   // customers cannot back-date a claim
        c.setFailureDescription(r.failureDescription().trim());
        c.setDamageDetails(r.damageDetails());
        c.setClaimAmount(r.claimAmount());
        c.setServiceCenter(r.serviceCenter());
        c.setStatus(ClaimStatus.SUBMITTED);
        c.setCreatedBy(actor);
        c.setUpdatedAt(Instant.now());
        claims.save(c);

        history.record(c, "CLAIM_SUBMITTED", "Claim registered by " + actor.getFullName());
        history.record(c, "WARRANTY_VALIDATION", warrantyMessage(c, w));
        audit.log("CLAIM_CREATE", "Claim", c.getId(), c.getClaimNumber());
        notifications.notifyRoles("NEW_CLAIM", "New claim " + c.getClaimNumber() + " submitted", "/claims/" + c.getId(), Role.CLAIMS_OFFICER);
        fraud.analyze(c);
        return c;
    }

    private String warrantyMessage(Claim c, Warranty w) {
        if (w == null) return "No warranty record found for serial " + c.getSerialNumber() + ". Coverage could not be verified.";
        if (c.getClaimDate().isAfter(w.getEndDate())) return "Warranty EXPIRED on " + w.getEndDate() + ".";
        if (c.getClaimDate().isBefore(w.getStartDate())) return "Warranty has not started (starts " + w.getStartDate() + ").";
        return "Within warranty (" + w.getStartDate() + " to " + w.getEndDate() + ", " + (w.getCoverageType() == null ? "standard" : w.getCoverageType()) + ").";
    }

    private String nextNumber() {
        String n;
        do {
            StringBuilder sb = new StringBuilder("CLM-" + LocalDate.now().getYear() + "-");
            for (int i = 0; i < 6; i++) sb.append(ALNUM.charAt(ThreadLocalRandom.current().nextInt(ALNUM.length())));
            n = sb.toString();
        } while (claims.existsByClaimNumber(n));   // retry on the (very unlikely) collision
        return n;
    }

    /** Customers are restricted to their own claims; staff may view all. */
    public Claim getAuthorized(Long id, User user) {
        Claim c = claims.findById(id).orElseThrow(() -> ApiException.notFound("Claim not found"));
        if (user.getRole() == Role.CUSTOMER && (user.getCustomer() == null || !user.getCustomer().getId().equals(c.getCustomer().getId())))
            throw ApiException.forbidden("You can only access your own claims");
        return c;
    }

    public Page<Claim> list(ClaimFilter f, Pageable p, User user) {
        if (user.getRole() == Role.CUSTOMER) {
            Long cid = user.getCustomer() == null ? -1L : user.getCustomer().getId();
            f = new ClaimFilter(f.status(), null, f.q(), f.from(), f.to(), null, null, cid);   // forces the customer filter, drops risk filter
        }
        return claims.findAll(ClaimSpecs.of(f), p);
    }

    public CustomerClaimView customerView(Claim c) {
        return new CustomerClaimView(c.getId(), c.getClaimNumber(), c.getSerialNumber(), c.getProduct() == null ? null : c.getProduct().getName(),
                c.getStatus(), c.getClaimDate(), c.getClaimAmount(), c.getFailureDescription(), c.getWarranty() == null ? null : c.getWarranty().getEndDate());
    }

    /** Final outcomes (Approved/Rejected) are reserved for managers: the AI and investigators cannot set them. */
    @Transactional
    public Claim updateStatus(Long id, StatusRequest r, User actor) {
        if (actor.getRole() == Role.CUSTOMER) throw ApiException.forbidden("Customers cannot change claim status");
        if ((r.status() == ClaimStatus.APPROVED || r.status() == ClaimStatus.REJECTED) && actor.getRole() != Role.MANAGER && actor.getRole() != Role.ADMIN)
            throw ApiException.forbidden("Only a Manager can approve or reject a claim");
        Claim c = getAuthorized(id, actor);
        ClaimStatus old = c.getStatus();
        c.setStatus(r.status());
        c.setUpdatedAt(Instant.now());
        claims.save(c);
        history.record(c, "STATUS_CHANGED", old + " -> " + r.status() + (r.comment() == null || r.comment().isBlank() ? "" : " | " + r.comment()));
        audit.log("CLAIM_STATUS", "Claim", c.getId(), old + " -> " + r.status());
        for (User u : users.findByCustomerId(c.getCustomer().getId()))
            notifications.notifyUser(u, "CLAIM_STATUS", "Your claim " + c.getClaimNumber() + " is now: " + r.status().name().replace('_', ' '), "/claims/" + c.getId());
        return c;
    }

    public List<ClaimHistory> history(Long claimId) { return historyRepo.findByClaimIdOrderByIdDesc(claimId); }
}
