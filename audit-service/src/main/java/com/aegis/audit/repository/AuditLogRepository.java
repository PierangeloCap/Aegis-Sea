package com.aegis.audit.repository;

import com.aegis.audit.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.Optional;

/**
 * Repository rigorosamente append-only: estende l'interfaccia marker
 * Repository<T, ID>
 * invece di JpaRepository, così nessun metodo delete/deleteById/deleteAll è
 * esposto
 * nemmeno a tempo di compilazione.
 */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog auditLog);

    Optional<AuditLog> findById(Long id);

    Page<AuditLog> findAll(Pageable pageable);

    Page<AuditLog> findByUserId(Long userId, Pageable pageable);

    Page<AuditLog> findByActionContainingIgnoreCase(String action, Pageable pageable);

    Page<AuditLog> findByOutcome(AuditLog.AuditOutcome outcome, Pageable pageable);

    long count();
}