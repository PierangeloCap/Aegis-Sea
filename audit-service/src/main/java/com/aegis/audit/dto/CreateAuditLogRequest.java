package com.aegis.audit.dto;

import com.aegis.audit.entity.AuditLog;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAuditLogRequest(

        // Opzionale: può essere null per eventi anonimi (es. LOGIN_FAILED)
        Long userId,

        @Size(max = 150, message = "L'email non può superare i 150 caratteri") String userEmail,

        @NotBlank(message = "Il ruolo utente è obbligatorio") @Size(max = 30, message = "Il ruolo non può superare i 30 caratteri") String userRole,

        @NotBlank(message = "L'azione è obbligatoria") @Size(max = 100, message = "L'azione non può superare i 100 caratteri") String action,

        @Size(max = 50, message = "Il tipo risorsa non può superare i 50 caratteri") String resourceType,

        @Size(max = 100, message = "L'ID risorsa non può superare i 100 caratteri") String resourceId,

        @NotNull(message = "L'esito è obbligatorio") AuditLog.AuditOutcome outcome,

        @Size(max = 500, message = "I dettagli non possono superare i 500 caratteri") String details,

        @Size(max = 45, message = "L'indirizzo IP non può superare i 45 caratteri") String sourceIp) {
}