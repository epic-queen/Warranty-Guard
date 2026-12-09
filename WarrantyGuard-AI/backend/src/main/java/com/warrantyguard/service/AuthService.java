package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.Customer;
import com.warrantyguard.entity.Enums.Role;
import com.warrantyguard.entity.User;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.CustomerRepository;
import com.warrantyguard.repository.UserRepository;
import com.warrantyguard.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final CustomerRepository customers;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuditService audit;
    private final NotificationService notifications;
    private final AppProperties props;

    public static UserInfo info(User u) {
        return new UserInfo(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getCustomer() == null ? null : u.getCustomer().getId());
    }

    /** Public self-registration always creates a CUSTOMER; staff accounts are created by an Admin only. */
    @Transactional
    public AuthResponse register(RegisterRequest r) {
        if (users.existsByEmailIgnoreCase(r.email())) throw ApiException.conflict("An account with this e-mail already exists");
        Customer c = new Customer();
        c.setName(r.fullName().trim());
        c.setEmail(r.email().trim().toLowerCase());
        c.setPhone(r.phone()); c.setAddress(r.address()); c.setCity(r.city()); c.setRegion(r.region()); c.setPostalCode(r.postalCode());
        customers.save(c);

        User u = new User();
        u.setFullName(r.fullName().trim());
        u.setEmail(r.email().trim().toLowerCase());
        u.setPasswordHash(encoder.encode(r.password()));   // never store the raw password
        u.setRole(Role.CUSTOMER);
        u.setCustomer(c);
        users.save(u);
        audit.logAs(u.getEmail(), "REGISTER", "User", u.getId(), "Customer self-registration");
        return new AuthResponse(jwt.generate(u), info(u));
    }

    @Transactional
    public AuthResponse login(LoginRequest r) {
        User u = users.findByEmailIgnoreCase(r.email().trim()).orElse(null);
        // Same message for unknown e-mail and wrong password: prevents account enumeration
        if (u == null || !u.isEnabled() || !encoder.matches(r.password(), u.getPasswordHash())) {
            audit.logAs(r.email(), "LOGIN_FAILED", "User", null, "Invalid credentials or disabled account");
            throw ApiException.unauthorized("Invalid e-mail or password");
        }
        u.setLastLoginAt(Instant.now());
        audit.logAs(u.getEmail(), "LOGIN", "User", u.getId(), "Successful login");   // user activity tracking
        return new AuthResponse(jwt.generate(u), info(u));
    }

    @Transactional
    public Map<String, Object> forgotPassword(ForgotRequest r) {
        Map<String, Object> out = new HashMap<>();
        out.put("message", "If that e-mail is registered, a reset link has been sent.");   // identical response either way
        users.findByEmailIgnoreCase(r.email().trim()).ifPresent(u -> {
            u.setResetToken(UUID.randomUUID().toString());
            u.setResetTokenExpiry(Instant.now().plusSeconds(30 * 60));
            audit.logAs(u.getEmail(), "PASSWORD_RESET_REQUESTED", "User", u.getId(), null);
            notifications.notifyUser(u, "PASSWORD_RESET", "Use this token to reset your password: " + u.getResetToken(), "/reset-password");
            if (props.getDev().isReturnResetToken()) out.put("devResetToken", u.getResetToken());   // DEV ONLY convenience
        });
        return out;
    }

    @Transactional
    public Map<String, String> resetPassword(ResetRequest r) {
        User u = users.findByResetToken(r.token()).orElseThrow(() -> ApiException.badRequest("Invalid or expired reset token"));
        if (u.getResetTokenExpiry() == null || u.getResetTokenExpiry().isBefore(Instant.now())) throw ApiException.badRequest("Invalid or expired reset token");
        u.setPasswordHash(encoder.encode(r.newPassword()));
        u.setResetToken(null);            // single use
        u.setResetTokenExpiry(null);
        audit.logAs(u.getEmail(), "PASSWORD_RESET", "User", u.getId(), null);
        return Map.of("message", "Password updated. You can now log in.");
    }
}
