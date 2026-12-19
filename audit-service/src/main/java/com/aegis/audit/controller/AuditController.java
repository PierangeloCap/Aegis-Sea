package com.aegis.audit.controller;

import com.aegis.audit.dto.AuditLogDto;
import com.aegis.audit.dto.AuditPageResponse;
import com.aegis.audit.dto.CreateAuditLogRequest;
import com.aegis.audit.entity.AuditLog;
import com.aegis.audit.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

/**
 * Controller REST rigorosamente append-only:
 * espone solo POST (inserimento) e GET (lettura paginata/dettaglio).
 * Nessun endpoint PUT, PATCH o DELETE è definito.
 */
@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditController {

    private static final Set<String> ALLOWED_READ_ROLES = Set.of("COMMANDER", "SUPER_ADMIN");

    private final AuditService auditService;

    /**
     * Registra un nuovo evento di audit (chiamato da Gateway o altri microservizi).
     */
    @PostMapping
    public ResponseEntity<AuditLogDto> recordEvent(@Valid @RequestBody CreateAuditLogRequest request) {
        AuditLogDto created = auditService.recordEvent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Restituisce i log di audit paginati in ordine cronologico inverso.
     * Endpoint protetto: riservato esclusivamente a COMMANDER e SUPER_ADMIN.
     */
    @GetMapping
    public ResponseEntity<AuditPageResponse> getAuditLogs(
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) AuditLog.AuditOutcome outcome) {

        requireAuditReadRole(userRole);
        return ResponseEntity.ok(auditService.getAuditLogs(page, size, userId, action, outcome));
    }

    /**
     * Dettaglio singolo evento di audit per ID.
     * Endpoint protetto: riservato esclusivamente a COMMANDER e SUPER_ADMIN.
     */
    @GetMapping("/{id}")
    public ResponseEntity<AuditLogDto> getAuditLogById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole) {

        requireAuditReadRole(userRole);
        return ResponseEntity.ok(auditService.getAuditLogById(id));
    }

    private void requireAuditReadRole(String userRole) {
        if (userRole == null || userRole.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Autenticazione richiesta: header X-User-Role mancante");
        }
        if (!ALLOWED_READ_ROLES.contains(userRole.trim().toUpperCase())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Accesso negato: consultazione audit riservata a COMMANDER e SUPER_ADMIN");
        }
    }
}