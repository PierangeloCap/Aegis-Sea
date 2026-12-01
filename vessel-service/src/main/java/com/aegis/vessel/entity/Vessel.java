package com.aegis.vessel.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;

@Entity
@Table(name = "vessels")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Vessel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "L'identificativo MMSI non può essere vuoto")
    @Column(nullable = false, unique = true)
    private String mmsi; // Codice univoco AIS marittimo (9 cifre)

    @NotBlank(message = "Il nome della nave non può essere vuoto")
    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VesselType type;

    @Column(nullable = false)
    private String flag; // Codice ISO bandiera (es. "IT", "GR", "PA")

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VesselStatus status;

    @Column(name = "speed_knots", nullable = false)
    private double speedKnots; // Velocità in nodi

    @Column(name = "heading_degrees", nullable = false)
    private double headingDegrees; // Rotta bussola (0 - 359 gradi)

    /**
     * Posizione GPS della nave in formato JTS Point.
     * SRID 4326 = WGS84 standard GPS (X = Longitudine, Y = Latitudine).
     */
    @Column(columnDefinition = "geometry(Point, 4326)", nullable = false)
    private Point location;

    @Column(name = "last_updated", nullable = false)
    private LocalDateTime lastUpdated;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.lastUpdated = LocalDateTime.now();
    }

    public enum VesselType {
        CARGO,
        TANKER,
        MILITARY_PATROL, // Motovedetta Marina / Guardia Costiera
        FISHING,
        SUSPECT_VESSEL, // Vettore sospetto o non cooperante
        UNKNOWN
    }

    public enum VesselStatus {
        NORMAL, // Navigazione regolare
        SUSPICIOUS, // Comportamento anomalo / transponder instabile
        INTERCEPTED, // Sotto controllo / intercettata da motovedetta
        HOSTILE // Intrusione confermata in zona interdetta
    }
}