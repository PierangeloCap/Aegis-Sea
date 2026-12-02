package com.aegis.auth.service;

import com.aegis.auth.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    // 64 caratteri HEX = 32 byte = 256 bit (HMAC-SHA256)
    private static final String TEST_SECRET = "4165676973536561537570657253656372657456657279536563757265323032";

    private JwtService jwtService;
    private User sampleCommander;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretHex", TEST_SECRET);
        ReflectionTestUtils.setField(jwtService, "expirationMs", 86_400_000L);

        sampleCommander = User.builder()
                .id(42L)
                .fullName("Mario Rossi")
                .email("mario@aegis.mil")
                .password("hashed")
                .role(User.Role.COMMANDER)
                .build();
    }

    @Test
    void generateTokenShouldContainEmailAndRoleAndBeValid() {
        String token = jwtService.generateToken(sampleCommander);

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractEmail(token)).isEqualTo("mario@aegis.mil");
        assertThat(jwtService.extractRole(token)).isEqualTo("COMMANDER");
    }

    @Test
    void isTokenValidShouldReturnFalseWhenSignatureIsTampered() {
        String token = jwtService.generateToken(sampleCommander);
        char lastChar = token.charAt(token.length() - 1);
        String tampered = token.substring(0, token.length() - 1) + (lastChar == 'a' ? 'b' : 'a');

        assertThat(jwtService.isTokenValid(tampered)).isFalse();
    }

    @Test
    void isTokenValidShouldReturnFalseWhenTokenIsExpired() {
        ReflectionTestUtils.setField(jwtService, "expirationMs", -1_000L);
        String expiredToken = jwtService.generateToken(sampleCommander);

        assertThat(jwtService.isTokenValid(expiredToken)).isFalse();
    }

    @Test
    void isTokenValidShouldReturnFalseWhenTokenIsMalformed() {
        assertThat(jwtService.isTokenValid("non.un.jwt")).isFalse();
    }
}