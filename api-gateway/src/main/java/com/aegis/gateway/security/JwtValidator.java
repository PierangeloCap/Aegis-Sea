package com.aegis.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.HexFormat;

@Component
public class JwtValidator {

    private final SecretKey signingKey;

    public JwtValidator(@Value("${jwt.secret}") String secretHex) {
        byte[] keyBytes = HexFormat.of().parseHex(secretHex);
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Valida firma HMAC-SHA256 e scadenza del token JWT emesso da auth-service,
     * estraendo i claim dell'utente in modo completamente stateless.
     */
    public AuthenticatedUser validateAndExtract(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String email = claims.getSubject();
        String role = claims.get("role", String.class);
        Object rawUserId = claims.get("userId");
        String fullName = claims.get("fullName", String.class);

        if (email == null || email.isBlank()
                || role == null || role.isBlank()
                || !(rawUserId instanceof Number numberId)) {
            throw new JwtException("Claims JWT obbligatori mancanti o non validi");
        }

        return new AuthenticatedUser(
                numberId.longValue(),
                email,
                role.trim().toUpperCase(),
                fullName != null ? fullName : "");
    }
}