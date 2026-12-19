package com.aegis.audit.dto;

import com.aegis.audit.entity.AuditLog;

import java.time.LocalDateTime;

public record AuditLogDto(
        Long id,
        Long userId,
        String userEmail,
        String userRole,
        String action,
        String resourceType,
        String resourceId,
        AuditLog.AuditOutcome outcome,
        String details,
        String sourceIp,
        LocalDateTime timestamp) {

    public static AuditLogDto of(AuditLog log) {
        return new AuditLogDto(
                log.getId(),
                log.getUserId(),
                log.getUserEmail(),
                log.getUserRole(),
                log.getAction(),
                log.getResourceType(),
                log.getResourceId(),
                log.getOutcome(),
                log.getDetails(),
                log.getSourceIp(),
                log.getTimestamp());
    }
}