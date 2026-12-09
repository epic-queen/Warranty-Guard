package com.warrantyguard.security;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/** Creates and validates signed JWT access tokens (HS256). */
@Service
public class JwtService {
    private final SecretKey key;
    private final long expirationMinutes;

    public JwtService(AppProperties props) {
        // HS256 needs a key of at least 256 bits (32 bytes)
        this.key = Keys.hmacShaKeyFor(props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = props.getJwt().getExpirationMinutes();
    }

    public String generate(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirationMinutes * 60)))   // session expiry
                .signWith(key)
                .compact();
    }

    /** Returns the e-mail (subject) when the token is valid and unexpired, otherwise empty. */
    public Optional<String> validateAndGetEmail(String token) {
        try {
            return Optional.ofNullable(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());
        } catch (Exception e) {   // expired, tampered, malformed ...
            return Optional.empty();
        }
    }
}
