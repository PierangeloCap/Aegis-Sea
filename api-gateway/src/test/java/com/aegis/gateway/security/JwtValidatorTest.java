package com.aegis.gateway.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtValidatorTest {

    private static final String SECRET_HEX = "4165676973536561537570657253656372657456657279536563757265323032";
    private static final String OTHER_SECRET_HEX = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    private JwtValidator jwtValidator;
    private SecretKey signingKey;

    @BeforeEach
    void setUp() {
        jwtValidator = new JwtValidator(SECRET_HEX);
        signingKey = Keys.hmacShaKeyFor(HexFormat.of().parseHex(SECRET_HEX));
    }

    @Test
    void validateAndExtractShouldParseValidToken() {
        String token = Jwts.builder()
                .subject("cmd@aegis.mil")
                .claim("role", "COMMANDER")
                .claim("userId", 42)
                .claim("fullName", "Mario Rossi")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(signingKey)
                .compact();

        AuthenticatedUser user = jwtValidator.validateAndExtract(token);

        assertThat(user.userId()).isEqualTo(42L);
        assertThat(user.email()).isEqualTo("cmd@aegis.mil");
        assertThat(user.role()).isEqualTo("COMMANDER");
        assertThat(user.fullName()).isEqualTo("Mario Rossi");
    }

    @Test
    void validateAndExtractShouldRejectExpiredToken() {
        String expired = Jwts.builder()
                .subject("cmd@aegis.mil")
                .claim("role", "COMMANDER")
                .claim("userId", 1L)
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(signingKey)
                .compact();

        assertThatThrownBy(() -> jwtValidator.validateAndExtract(expired))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndExtractShouldRejectTamperedSignature() {
        SecretKey wrongKey = Keys.hmacShaKeyFor(HexFormat.of().parseHex(OTHER_SECRET_HEX));
        String forged = Jwts.builder()
                .subject("hacker@evil.io")
                .claim("role", "SUPER_ADMIN")
                .claim("userId", 1L)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(wrongKey)
                .compact();

        assertThatThrownBy(() -> jwtValidator.validateAndExtract(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndExtractShouldRejectMalformedToken() {
        assertThatThrownBy(() -> jwtValidator.validateAndExtract("not.a.valid.jwt"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAndExtractShouldRejectTokenMissingRequiredClaims() {
        String incomplete = Jwts.builder()
                .subject("cmd@aegis.mil")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(signingKey)
                .compact();

        assertThatThrownBy(() -> jwtValidator.validateAndExtract(incomplete))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("obbligatori");
    }
}