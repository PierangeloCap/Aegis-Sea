package com.aegis.vessel.service;

import com.aegis.vessel.dto.TacticalAlertDto;
import com.aegis.vessel.dto.VesselDto;
import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;
import com.aegis.vessel.repository.RestrictedZoneRepository;
import com.aegis.vessel.repository.VesselRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VesselSimulatorServiceTest {

    @Mock
    private VesselRepository vesselRepository;

    @Mock
    private RestrictedZoneRepository restrictedZoneRepository;

    @Mock
    private GeofencingService geofencingService;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private VesselSimulatorService vesselSimulatorService;

    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    @Test
    void simulateMovementShouldMarkCargoAsHostileAndBroadcastAlertOnIntrusion() {
        Vessel cargo = buildVessel("247100001", "MSC Intruder", Vessel.VesselType.CARGO,
                Vessel.VesselStatus.NORMAL, 15.0, 36.35, 12.75);
        Point movedPoint = geometryFactory.createPoint(new Coordinate(12.76, 36.35));

        TacticalAlertDto alert = new TacticalAlertDto(
                cargo.getMmsi(), cargo.getName(), "Zona Militare Stretto di Sicilia",
                RestrictedZone.RiskLevel.CRITICAL_DEFENSE, 36.35, 12.76, "INTRUSIONE", LocalDateTime.now());

        when(vesselRepository.findAll()).thenReturn(List.of(cargo));
        when(geofencingService.createPoint(anyDouble(), anyDouble())).thenReturn(movedPoint);
        when(geofencingService.evaluateVesselPosition(cargo)).thenReturn(Optional.of(alert));

        vesselSimulatorService.simulateMovementAndBroadcast();

        assertThat(cargo.getStatus()).isEqualTo(Vessel.VesselStatus.HOSTILE);
        verify(vesselRepository).saveAll(anyList());
        verify(messagingTemplate).convertAndSend(eq("/topic/vessels"), anyList());
        verify(messagingTemplate).convertAndSend("/topic/alerts", alert);
    }

    @Test
    void simulateMovementShouldExemptMilitaryPatrolFromHostileAlerts() {
        Vessel patrol = buildVessel("247001001", "ITS Cassiopea", Vessel.VesselType.MILITARY_PATROL,
                Vessel.VesselStatus.NORMAL, 18.0, 36.35, 12.75);
        Point movedPoint = geometryFactory.createPoint(new Coordinate(12.76, 36.35));

        TacticalAlertDto alert = new TacticalAlertDto(
                patrol.getMmsi(), patrol.getName(), "Zona Militare",
                RestrictedZone.RiskLevel.CRITICAL_DEFENSE, 36.35, 12.76, "INTRUSIONE", LocalDateTime.now());

        when(vesselRepository.findAll()).thenReturn(List.of(patrol));
        when(geofencingService.createPoint(anyDouble(), anyDouble())).thenReturn(movedPoint);
        when(geofencingService.evaluateVesselPosition(patrol)).thenReturn(Optional.of(alert));

        vesselSimulatorService.simulateMovementAndBroadcast();

        assertThat(patrol.getStatus()).isEqualTo(Vessel.VesselStatus.NORMAL);
        verify(messagingTemplate).convertAndSend(eq("/topic/vessels"), anyList());
        verify(messagingTemplate, never()).convertAndSend(eq("/topic/alerts"), any(TacticalAlertDto.class));
    }

    @Test
    void simulateMovementShouldResetHostileToNormalWhenExitingRestrictedZone() {
        Vessel cargo = buildVessel("247100001", "MSC Leaving", Vessel.VesselType.CARGO,
                Vessel.VesselStatus.HOSTILE, 14.0, 38.00, 14.00);
        Point movedPoint = geometryFactory.createPoint(new Coordinate(14.01, 38.00));

        when(vesselRepository.findAll()).thenReturn(List.of(cargo));
        when(geofencingService.createPoint(anyDouble(), anyDouble())).thenReturn(movedPoint);
        when(geofencingService.evaluateVesselPosition(cargo)).thenReturn(Optional.empty());

        vesselSimulatorService.simulateMovementAndBroadcast();

        assertThat(cargo.getStatus()).isEqualTo(Vessel.VesselStatus.NORMAL);
    }

    @Test
    void simulateVesselDistressShouldStopVesselAndMarkSuspicious() {
        Vessel civil = buildVessel("247100001", "MSC Etna", Vessel.VesselType.CARGO,
                Vessel.VesselStatus.NORMAL, 14.0, 37.50, 14.20);

        when(vesselRepository.findAll()).thenReturn(List.of(civil));
        when(vesselRepository.save(any(Vessel.class))).thenAnswer(inv -> inv.getArgument(0));

        VesselDto result = vesselSimulatorService.simulateVesselDistress();

        assertThat(result.speedKnots()).isZero();
        assertThat(result.status()).isEqualTo(Vessel.VesselStatus.SUSPICIOUS);
        verify(messagingTemplate).convertAndSend(eq("/topic/alerts"), any(TacticalAlertDto.class));
    }

    @Test
    void simulateVesselDistressShouldThrowConflictWhenNoNormalCivilVesselFound() {
        Vessel patrol = buildVessel("247001001", "ITS Cassiopea", Vessel.VesselType.MILITARY_PATROL,
                Vessel.VesselStatus.NORMAL, 18.0, 36.75, 12.60);
        when(vesselRepository.findAll()).thenReturn(List.of(patrol));

        assertThatThrownBy(() -> vesselSimulatorService.simulateVesselDistress())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT");
    }

    private Vessel buildVessel(String mmsi, String name, Vessel.VesselType type,
            Vessel.VesselStatus status, double speed, double lat, double lon) {
        return Vessel.builder()
                .id(1L)
                .mmsi(mmsi)
                .name(name)
                .type(type)
                .flag("IT")
                .status(status)
                .speedKnots(speed)
                .headingDegrees(90.0)
                .location(geometryFactory.createPoint(new Coordinate(lon, lat)))
                .lastUpdated(LocalDateTime.now())
                .build();
    }
}