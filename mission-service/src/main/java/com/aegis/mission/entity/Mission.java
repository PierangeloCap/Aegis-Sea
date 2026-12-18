package com.aegis.mission.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "missions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Mission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(name = "mission_code", nullable = false, unique = true)
    private String missionCode; // Es. "MSN-20261218-A1B2"

    // Riferimenti logici al vettore in vessel-service (Database-per-Service:
    // nessuna FK cross-DB)
    @NotNull
    @Column(name = "target_vessel_id", nullable = false)
    private Long targetVesselId;

    @NotBlank
    @Column(name = "target_vessel_mmsi", nullable = false)
    private String targetVesselMmsi;

    @NotBlank
    @Column(name = "target_vessel_name", nullable = false)
    private String targetVesselName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MissionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MissionPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MissionStatus status;

    // FK reale verso tabella assets (stesso DB ops_db)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    // Riferimenti logici al COMMANDER in auth-service (da claim JWT propagati dal
    // Gateway)
    @NotNull
    @Column(name = "authorized_by_user_id", nullable = false)
    private Long authorizedByUserId;

    @NotBlank
    @Column(name = "authorized_by_email", nullable = false)
    private String authorizedByEmail;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public enum MissionType {
        INTERCEPTION, // Intercettazione vettore ostile / intruso
        SEARCH_AND_RESCUE, // Soccorso in mare / avaria
        SURVEILLANCE // Sorveglianza e scorta
    }

    public enum MissionPriority {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public enum MissionStatus {
        AUTHORIZED, // Ordine autorizzato dal COMMANDER, asset assegnato
        IN_PROGRESS, // Unità operativa in rotta / intervento in corso
        COMPLETED, // Missione conclusa (libera l'asset -> AVAILABLE)
        ABORTED // Missione annullata (libera l'asset -> AVAILABLE)
    }
}