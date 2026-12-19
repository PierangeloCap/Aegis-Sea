package com.aegis.gateway.security;

public record AuthenticatedUser(
        Long userId,
        String email,
        String role,
        String fullName) {
}