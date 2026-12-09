package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.service.AuthService;
import com.warrantyguard.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;

    @PostMapping("/api/auth/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest r) { return auth.register(r); }

    @PostMapping("/api/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) { return auth.login(r); }

    @PostMapping("/api/auth/forgot-password")
    public Map<String, Object> forgot(@Valid @RequestBody ForgotRequest r) { return auth.forgotPassword(r); }

    @PostMapping("/api/auth/reset-password")
    public Map<String, String> reset(@Valid @RequestBody ResetRequest r) { return auth.resetPassword(r); }

    /** Who am I? Used by the frontend to restore a session after a page refresh. */
    @GetMapping("/api/me")
    public UserInfo me() { return AuthService.info(CurrentUser.get()); }
}
