package com.warrantyguard.service;

import com.warrantyguard.entity.AuditLog;
import com.warrantyguard.entity.User;
import com.warrantyguard.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Writes the immutable audit trail: who did what, to which record, from which IP, and when. */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repo;

    public void log(String action, String entityType, Object entityId, String detail) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String user = (auth != null && auth.getPrincipal() instanceof User u) ? u.getEmail() : "system";
        logAs(user, action, entityType, entityId, detail);
    }

    /** Used when no user is authenticated yet (e.g. login attempts). */
    public void logAs(String username, String action, String entityType, Object entityId, String detail) {
        AuditLog a = new AuditLog();
        a.setUsername(username);
        a.setAction(action);
        a.setEntityType(entityType);
        a.setEntityId(entityId == null ? null : String.valueOf(entityId));
        a.setDetail(detail != null && detail.length() > 990 ? detail.substring(0, 990) : detail);
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes s) a.setIpAddress(s.getRequest().getRemoteAddr());
        repo.save(a);
    }
}
