package com.warrantyguard.security;

import com.warrantyguard.entity.User;
import com.warrantyguard.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** Runs on every request: reads "Authorization: Bearer <jwt>", validates it and logs the user in for this request only. */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UserRepository users;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            jwt.validateAndGetEmail(header.substring(7)).flatMap(users::findByEmailIgnoreCase).ifPresent(u -> {
                if (u.isEnabled()) authenticate(u);   // disabled accounts are rejected even with a valid token
            });
        }
        chain.doFilter(req, res);
    }

    private void authenticate(User u) {
        // "ROLE_" prefix is what hasRole('ADMIN') expressions look for
        var auth = new UsernamePasswordAuthenticationToken(u, null, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name())));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
