package com.aegis.audit.service;

import com.aegis.audit.dto.AuditLogDto;
import com.aegis.audit.dto.AuditPageResponse;
import com.aegis.audit.dto.CreateAuditLogRequest;
import com.aegis.audit.entity.AuditLog;
import com.aegis.audit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 100;

    private final AuditLogRepository auditLogRepository;

    /**
     * Registra un nuovo evento di audit in modalità rigorosamente append-only
     * (sempre INSERT).
     */
    @Transactional
    public AuditLogDto recordEvent(CreateAuditLogRequest request) {
        AuditLog entry = AuditLog.builder()
                .userId(request.userId())
                .userEmail(request.userEmail())
                .userRole(request.userRole().trim().toUpperCase())
                .action(request.action().trim().toUpperCase())
                .resourceType(request.resourceType() != null ? request.resourceType().trim().toUpperCase() : null)
                .resourceId(request.resourceId())
                .outcome(request.outcome())
                .details(request.details())
                .sourceIp(request.sourceIp())
                .timestamp(LocalDateTime.now(ZoneOffset.UTC))
                .build();

        AuditLog saved = auditLogRepository.save(entry);
        log.info("AUDIT [{}] action={} user={}({}) outcome={} resource={}:{}",
                saved.getId(), saved.getAction(), saved.getUserId(), saved.getUserRole(),
                saved.getOutcome(), saved.getResourceType(), saved.getResourceId());

        return AuditLogDto.of(saved);
    }

    /**
     * Restituisce i log di audit paginati in ordine cronologico inverso (più
     * recenti prima),
     * con filtro opzionale per userId, action oppure outcome.
     */
    @Transactional(readOnly = true)
    public AuditPageResponse getAuditLogs(
            int page,
            int size,
            Long userId,
            String action,
            AuditLog.AuditOutcome outcome) {

        int safePage = Math.max(page, 0);
        int safeSize = (size <= 0) ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "timestamp", "id"));

        Page<AuditLog> result;
        if (userId != null) {
            result = auditLogRepository.findByUserId(userId, pageable);
        } else if (action != null && !action.isBlank()) {
            result = auditLogRepository.findByActionContainingIgnoreCase(action.trim(), pageable);
        } else if (outcome != null) {
            result = auditLogRepository.findByOutcome(outcome, pageable);
        } else {
            result = auditLogRepository.findAll(pageable);
        }

        return AuditPageResponse.of(result);
    }

    @Transactional(readOnly = true)
    public AuditLogDto getAuditLogById(Long id) {
        AuditLog entry = auditLogRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Record di audit non trovato con ID: " + id));
        return AuditLogDto.of(entry);
    }
}