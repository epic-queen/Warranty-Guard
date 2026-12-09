package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.AuditLog;
import com.warrantyguard.entity.Enums.Role;
import com.warrantyguard.entity.User;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.AuditLogRepository;
import com.warrantyguard.repository.UserRepository;
import com.warrantyguard.service.AuditService;
import com.warrantyguard.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AdminController {
    private final UserRepository users;
    private final AuditLogRepository auditRepo;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    @PreAuthorize("hasRole('ADMIN')") @GetMapping("/api/admin/users")
    public List<User> users() { return users.findAll(Sort.by("id")); }

    @PreAuthorize("hasRole('ADMIN')") @PostMapping("/api/admin/users") @ResponseStatus(HttpStatus.CREATED)
    public User create(@Valid @RequestBody AdminCreateUser r) {
        if (users.existsByEmailIgnoreCase(r.email())) throw ApiException.conflict("E-mail already registered");
        User u = new User();
        u.setFullName(r.fullName().trim()); u.setEmail(r.email().trim().toLowerCase()); u.setRole(r.role());
        u.setPasswordHash(encoder.encode(r.password()));
        users.save(u);
        audit.log("USER_CREATE", "User", u.getId(), u.getEmail() + " as " + u.getRole());
        return u;
    }

    @PreAuthorize("hasRole('ADMIN')") @PutMapping("/api/admin/users/{id}")
    public User update(@PathVariable Long id, @RequestBody AdminUpdateUser r) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (u.getId().equals(CurrentUser.get().getId()) && ((r.enabled() != null && !r.enabled()) || (r.role() != null && r.role() != Role.ADMIN)))
            throw ApiException.badRequest("You cannot disable or demote your own account");   // prevents locking the last admin out
        if (r.role() != null) u.setRole(r.role());
        if (r.enabled() != null) u.setEnabled(r.enabled());
        users.save(u);
        audit.log("USER_UPDATE", "User", id, "role=" + u.getRole() + ", enabled=" + u.isEnabled());
        return u;
    }

    @PreAuthorize("hasRole('ADMIN')") @GetMapping("/api/admin/audit-logs")
    public Page<AuditLog> logs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return auditRepo.findAll(PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "id")));
    }

    /** Dropdown source for case assignment (staff only). */
    @PreAuthorize("hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')") @GetMapping("/api/users/investigators")
    public List<UserInfo> investigators() {
        return users.findByRoleAndEnabledTrue(Role.INVESTIGATOR).stream().map(u -> new UserInfo(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), null)).toList();
    }
}
