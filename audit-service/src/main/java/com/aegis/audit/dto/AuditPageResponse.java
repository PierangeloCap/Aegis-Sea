package com.aegis.audit.dto;

import com.aegis.audit.entity.AuditLog;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Wrapper DTO stabile per le risposte paginate: evita la serializzazione
 * diretta
 * di Spring Data PageImpl (deprecata/instabile) e fornisce un contratto JSON
 * pulito per Angular.
 */
public record AuditPageResponse(
        List<AuditLogDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static AuditPageResponse of(Page<AuditLog> pageData) {
        return new AuditPageResponse(
                pageData.getContent().stream().map(AuditLogDto::of).toList(),
                pageData.getNumber(),
                pageData.getSize(),
                pageData.getTotalElements(),
                pageData.getTotalPages(),
                pageData.isFirst(),
                pageData.isLast());
    }
}