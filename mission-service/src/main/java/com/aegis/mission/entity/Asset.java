package com.aegis.mission.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "assets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Il callsign dell'unità non può essere vuoto")
    @Column(nullable = false, unique = true)
    private String callsign; // Es. "CP-940", "MM-EH101-01"

    @NotBlank(message = "Il nome dell'unità non può essere vuoto")
    @Column(nullable = false)
    private String name; // Es. "Pattugliatore d'Altura Dattilo"

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssetType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssetStatus status;

    @NotBlank(message = "La base operativa non può essere vuota")
    @Column(name = "base_location", nullable = false)
    private String baseLocation; // Es. "Augusta (SR)", "Lampedusa (AG)"

    @Column(name = "max_speed_knots", nullable = false)
    private double maxSpeedKnots;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public enum AssetType {
        PATROL_VESSEL, // Pattugliatore / Motovedetta d'altura
        HELICOPTER, // Elicottero navale SAR / intercettazione
        MARITIME_DRONE, // UAV da ricognizione marittima
        FRIGATE // Unità navale maggiore Marina Militare
    }

    public enum AssetStatus {
        AVAILABLE, // Pronto al dispiegamento
        DEPLOYED, // Impegnato in missione attiva
        MAINTENANCE // In manutenzione / fuori servizio
    }
}