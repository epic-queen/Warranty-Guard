package com.warrantyguard.service;

import com.warrantyguard.entity.Claim;
import com.warrantyguard.entity.ClaimHistory;
import com.warrantyguard.repository.ClaimHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import com.warrantyguard.entity.User;

/** Appends a timeline entry to a claim (claim_history table). */
@Service
@RequiredArgsConstructor
public class ClaimHistoryService {
    private final ClaimHistoryRepository repo;

    public void record(Claim claim, String action, String detail) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        ClaimHistory h = new ClaimHistory();
        h.setClaim(claim);
        h.setAction(action);
        h.setDetail(detail != null && detail.length() > 990 ? detail.substring(0, 990) : detail);
        h.setActor((auth != null && auth.getPrincipal() instanceof User u) ? u.getFullName() : "System");
        repo.save(h);
    }
}
