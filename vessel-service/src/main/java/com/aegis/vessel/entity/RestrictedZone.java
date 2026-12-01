package com.aegis.vessel.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.locationtech.jts.geom.Polygon;

import java.time.LocalDateTime;

@Entity
@Table(name = "restricted_zones")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RestrictedZone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Il nome della zona non può essere vuoto")
    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false)
    private RiskLevel riskLevel;

    /**
     * Perimetro chiuso dell'area interdetta (SRID 4326).
     * Usato da PostGIS (st_contains) per rilevare intrusioni.
     */
    @Column(columnDefinition = "geometry(Polygon, 4326)", nullable = false)
    private Polygon area;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public enum RiskLevel {
        MONITORED, // Area sotto osservazione
        RESTRICTED, // Area militare / navigazione vietata senza permesso
        CRITICAL_DEFENSE // Zona rossa ad alta criticità (allarme immediato)
    }
}