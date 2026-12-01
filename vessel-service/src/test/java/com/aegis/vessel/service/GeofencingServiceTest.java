package com.aegis.vessel.service;

import com.aegis.vessel.dto.TacticalAlertDto;
import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;
import com.aegis.vessel.repository.RestrictedZoneRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GeofencingServiceTest {

    @Mock
    private RestrictedZoneRepository restrictedZoneRepository;

    @Captor
    private ArgumentCaptor<List<RestrictedZone>> zonesCaptor;

    @InjectMocks
    private GeofencingService geofencingService;

    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    @Test
    void createPointShouldMapLongitudeToXAndLatitudeToYWithSrid4326() {
        Point point = geofencingService.createPoint(36.35, 12.75);

        assertThat(point.getSRID()).isEqualTo(4326);
        assertThat(point.getY()).isEqualTo(36.35); // Latitudine
        assertThat(point.getX()).isEqualTo(12.75); // Longitudine
    }

    @Test
    void calculateDistanceKmShouldReturnAccurateGeodesicDistance() {
        Point augusta = geofencingService.createPoint(37.23, 15.22);
        Point malta = geofencingService.createPoint(35.90, 14.51);

        double distanceKm = geofencingService.calculateDistanceKm(augusta, malta);

        assertThat(distanceKm).isBetween(150.0, 175.0);
        assertThat(geofencingService.calculateDistanceKm(augusta, augusta))
                .isCloseTo(0.0, within(0.001));
    }

    @Test
    void evaluateVesselPositionShouldReturnEmptyWhenOutsideRestrictedZones() {
        Vessel vessel = buildTestVessel("247100001", "MSC Test", 38.0, 14.0);
        when(restrictedZoneRepository.findZonesContainingPoint(vessel.getLocation()))
                .thenReturn(List.of());

        Optional<TacticalAlertDto> result = geofencingService.evaluateVesselPosition(vessel);

        assertThat(result).isEmpty();
    }

    @Test
    void evaluateVesselPositionShouldSelectHighestRiskZoneWhenMultipleViolated() {
        Vessel vessel = buildTestVessel("999000001", "Ghost Raider", 36.35, 12.75);

        RestrictedZone monitored = RestrictedZone.builder()
                .name("Zona Vigilata")
                .description("Test")
                .riskLevel(RestrictedZone.RiskLevel.MONITORED)
                .area(samplePolygon())
                .build();

        RestrictedZone critical = RestrictedZone.builder()
                .name("Zona Militare Stretto di Sicilia")
                .description("Test")
                .riskLevel(RestrictedZone.RiskLevel.CRITICAL_DEFENSE)
                .area(samplePolygon())
                .build();

        when(restrictedZoneRepository.findZonesContainingPoint(vessel.getLocation()))
                .thenReturn(List.of(monitored, critical));

        Optional<TacticalAlertDto> result = geofencingService.evaluateVesselPosition(vessel);

        TacticalAlertDto alert = result.orElseThrow();
        assertThat(alert.zoneName()).isEqualTo("Zona Militare Stretto di Sicilia");
        assertThat(alert.riskLevel()).isEqualTo(RestrictedZone.RiskLevel.CRITICAL_DEFENSE);
        assertThat(alert.message()).contains("Ghost Raider", "CRITICAL_DEFENSE");
    }

    @Test
    void seedDefaultRestrictedZonesShouldSaveThreeZonesWhenEmpty() {
        when(restrictedZoneRepository.count()).thenReturn(0L);

        geofencingService.seedDefaultRestrictedZones();

        verify(restrictedZoneRepository, times(1)).saveAll(zonesCaptor.capture());
        assertThat(zonesCaptor.getValue()).hasSize(3);
    }

    @Test
    void seedDefaultRestrictedZonesShouldSkipWhenDatabaseAlreadyPopulated() {
        when(restrictedZoneRepository.count()).thenReturn(3L);

        geofencingService.seedDefaultRestrictedZones();

        verify(restrictedZoneRepository, never()).saveAll(anyList());
    }

    private Vessel buildTestVessel(String mmsi, String name, double lat, double lon) {
        return Vessel.builder()
                .mmsi(mmsi)
                .name(name)
                .type(Vessel.VesselType.CARGO)
                .flag("IT")
                .status(Vessel.VesselStatus.NORMAL)
                .speedKnots(14.0)
                .headingDegrees(90.0)
                .location(geometryFactory.createPoint(new Coordinate(lon, lat)))
                .build();
    }

    private Polygon samplePolygon() {
        Coordinate[] coords = new Coordinate[] {
                new Coordinate(12.4, 36.15),
                new Coordinate(13.1, 36.15),
                new Coordinate(13.1, 36.55),
                new Coordinate(12.4, 36.55),
                new Coordinate(12.4, 36.15)
        };
        return geometryFactory.createPolygon(coords);
    }
}