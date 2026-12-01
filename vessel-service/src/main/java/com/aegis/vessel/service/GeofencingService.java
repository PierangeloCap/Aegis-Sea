package com.aegis.vessel.service;

import com.aegis.vessel.dto.RestrictedZoneDto;
import com.aegis.vessel.dto.TacticalAlertDto;
import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;
import com.aegis.vessel.repository.RestrictedZoneRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class GeofencingService {

    private final RestrictedZoneRepository restrictedZoneRepository;

    // GeometryFactory configurata su SRID 4326 (WGS84 GPS)
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    /**
     * Popola automaticamente 3 aree militari interdette nel Mediterraneo Centrale
     * all'avvio dell'applicazione, se il database è ancora vuoto.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedDefaultRestrictedZones() {
        if (restrictedZoneRepository.count() > 0) {
            return;
        }

        List<RestrictedZone> zones = List.of(
                RestrictedZone.builder()
                        .name("Zona Militare Stretto di Sicilia")
                        .description("Area di interdizione navale a sud di Pantelleria - Poligono NATO")
                        .riskLevel(RestrictedZone.RiskLevel.CRITICAL_DEFENSE)
                        .area(createRectanglePolygon(12.40, 36.15, 13.10, 36.55))
                        .build(),
                RestrictedZone.builder()
                        .name("Area Riservata Rada di Augusta")
                        .description("Fascia di sicurezza militare al largo della base navale di Augusta")
                        .riskLevel(RestrictedZone.RiskLevel.RESTRICTED)
                        .area(createRectanglePolygon(15.35, 37.05, 15.85, 37.40))
                        .build(),
                RestrictedZone.builder()
                        .name("Corridoio Vigilato Golfo di Taranto")
                        .description("Zona di sorveglianza marittima per esercitazioni navali")
                        .riskLevel(RestrictedZone.RiskLevel.MONITORED)
                        .area(createRectanglePolygon(17.20, 39.55, 17.80, 39.95))
                        .build());

        restrictedZoneRepository.saveAll(zones);
        log.info("✅ Seeded {} restricted maritime zones into PostGIS", zones.size());
    }

    /**
     * Verifica su PostGIS (st_contains) se la nave si trova dentro almeno una zona
     * interdetta.
     * In caso di violazione di più zone sovrapposte, restituisce l'allarme a
     * rischio più alto.
     */
    @Transactional(readOnly = true)
    public Optional<TacticalAlertDto> evaluateVesselPosition(Vessel vessel) {
        List<RestrictedZone> violatedZones = restrictedZoneRepository.findZonesContainingPoint(vessel.getLocation());

        if (violatedZones.isEmpty()) {
            return Optional.empty();
        }

        RestrictedZone highestRiskZone = violatedZones.stream()
                .max(Comparator.comparingInt(z -> z.getRiskLevel().ordinal()))
                .orElse(violatedZones.getFirst());

        String alertMessage = String.format(
                "INTRUSIONE RILEVATA: %s (MMSI %s) ha violato '%s' [%s]",
                vessel.getName(),
                vessel.getMmsi(),
                highestRiskZone.getName(),
                highestRiskZone.getRiskLevel());

        return Optional.of(TacticalAlertDto.of(vessel, highestRiskZone, alertMessage));
    }

    @Transactional(readOnly = true)
    public List<RestrictedZoneDto> getAllZones() {
        return restrictedZoneRepository.findAll()
                .stream()
                .map(RestrictedZoneDto::of)
                .toList();
    }

    /**
     * Crea un Point JTS WGS84.
     * Attenzione: JTS utilizza ordine cartesiano (X = Longitudine, Y = Latitudine).
     */
    public Point createPoint(double latitude, double longitude) {
        return geometryFactory.createPoint(new Coordinate(longitude, latitude));
    }

    /**
     * Calcola la distanza geodetica reale in km tra due punti (formula di
     * Haversine).
     * Evita la distorsione di p1.distance(p2) che su SRID 4326 restituirebbe gradi
     * e non km.
     */
    public double calculateDistanceKm(Point p1, Point p2) {
        final double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(p2.getY() - p1.getY());
        double dLon = Math.toRadians(p2.getX() - p1.getX());
        double lat1 = Math.toRadians(p1.getY());
        double lat2 = Math.toRadians(p2.getY());

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2)
                        * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }

    private Polygon createRectanglePolygon(double minLon, double minLat, double maxLon, double maxLat) {
        Coordinate[] coords = new Coordinate[] {
                new Coordinate(minLon, minLat),
                new Coordinate(maxLon, minLat),
                new Coordinate(maxLon, maxLat),
                new Coordinate(minLon, maxLat),
                new Coordinate(minLon, minLat) // Il primo e l'ultimo vertice DEVONO coincidere per chiudere il poligono
        };
        return geometryFactory.createPolygon(coords);
    }
}