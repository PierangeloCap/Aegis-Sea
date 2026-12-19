package com.aegis.audit.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Immutable // Hibernate non genera mai SQL UPDATE e disabilita il dirty-checking
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_timestamp", columnList = "timestamp"),
        @Index(name = "idx_audit_user_id", columnList = "user_id"),
        @Index(name = "idx_audit_action", columnList = "action")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Può essere null per eventi anonimi falliti (es. LOGIN_FAILED su email
    // inesistente)
    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Column(name = "user_email", updatable = false, length = 150)
    private String userEmail;

    @NotBlank(message = "Il ruolo utente è obbligatorio")
    @Column(name = "user_role", nullable = false, updatable = false, length = 30)
    private String userRole; // OPERATOR, COMMANDER, SUPER_ADMIN, ANONYMOUS, SYSTEM

    @NotBlank(message = "L'azione è obbligatoria")
    @Column(nullable = false, updatable = false, length = 100)
    private String action; // Es. MISSION_INTERCEPT_AUTHORIZED, LOGIN_SUCCESS, ACCESS_DENIED

    @Column(name = "resource_type", updatable = false, length = 50)
    private String resourceType; // Es. MISSION, VESSEL, AUTH, ASSET

    @Column(name = "resource_id", updatable = false, length = 100)
    private String resourceId; // Es. MSN-20261219-A1B2

    @NotNull(message = "L'esito è obbligatorio")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private AuditOutcome outcome;

    @Column(updatable = false, length = 500)
    private String details;

    @Column(name = "source_ip", updatable = false, length = 45)
    private String sourceIp; // Compatibile IPv4 e IPv6

    @Column(nullable = false, updatable = false)
    private LocalDateTime timestamp; // Sempre UTC

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    @PreUpdate
    protected void onUpdate() {
        throw new UnsupportedOperationException(
                "I record di audit sono immutabili (append-only): UPDATE non consentito");
    }

    @PreRemove
    protected void onRemove() {
        throw new UnsupportedOperationException(
                "I record di audit sono immutabili (append-only): DELETE non consentito");
    }

    public enum AuditOutcome {
        SUCCESS, // Operazione completata con successo
        DENIED, // Tentativo bloccato per mancanza di permessi / JWT non valido (401/403)
        FAILURE // Errore operativo / validazione fallita
    }
}