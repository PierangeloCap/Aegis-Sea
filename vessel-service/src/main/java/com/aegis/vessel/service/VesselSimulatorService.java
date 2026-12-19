package com.aegis.vessel.service;

import com.aegis.vessel.dto.TacticalAlertDto;
import com.aegis.vessel.dto.VesselDto;
import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;
import com.aegis.vessel.repository.RestrictedZoneRepository;
import com.aegis.vessel.repository.VesselRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Point;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
@Slf4j
public class VesselSimulatorService {

    // Limiti geografici del Mediterraneo Centrale per mantenere le navi nell'area
    // operativa
    private static final double MIN_LAT = 35.30;
    private static final double MAX_LAT = 39.80;
    private static final double MIN_LON = 11.30;
    private static final double MAX_LON = 18.20;

    // Fattore di accelerazione temporale: rende fluido e visibile il moto sulla
    // mappa durante la demo
    private static final double SIMULATION_SPEED_MULTIPLIER = 25.0;

    private final VesselRepository vesselRepository;
    private final RestrictedZoneRepository restrictedZoneRepository;
    private final GeofencingService geofencingService;
    private final SimpMessagingTemplate messagingTemplate;

    @Value("${aegis.simulation.vessel-count:15}")
    private int initialVesselCount;

    private final Random random = new Random();

    /**
     * Popola la flotta iniziale (3 motovedette + 12 mercantili/pescherecci) in
     * acque aperte,
     * fuori dalle zone interdette, così il radar parte in stato calmo.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedInitialFleet() {
        if (vesselRepository.count() > 0) {
            return;
        }

        List<Vessel> baseFleet = List.of(
                // Motovedette militari italiane
                buildVessel("247001001", "ITS Nave Cassiopea", Vessel.VesselType.MILITARY_PATROL, "IT", 18.0, 135,
                        36.75, 12.60),
                buildVessel("247001002", "CP-940 U. Diciotti", Vessel.VesselType.MILITARY_PATROL, "IT", 21.0, 180,
                        37.25, 15.20),
                buildVessel("247001003", "ITS Nave Borsini", Vessel.VesselType.MILITARY_PATROL, "IT", 16.5, 90, 39.75,
                        17.05),
                // Traffico civile e commerciale nel Mediterraneo Centrale
                buildVessel("247100001", "MSC Mediterraneo", Vessel.VesselType.CARGO, "IT", 14.2, 110, 38.30, 13.90),
                buildVessel("247100002", "MV Palermo Express", Vessel.VesselType.CARGO, "IT", 16.0, 320, 38.55, 14.30),
                buildVessel("247100003", "MT Etna Star", Vessel.VesselType.TANKER, "MT", 11.5, 95, 35.85, 13.70),
                buildVessel("247100004", "F/V Stella del Sud", Vessel.VesselType.FISHING, "IT", 7.5, 240, 36.90, 11.75),
                buildVessel("247100005", "MV Ionian Spirit", Vessel.VesselType.CARGO, "GR", 15.0, 210, 38.10, 16.60),
                buildVessel("247100006", "MT Levant Sun", Vessel.VesselType.TANKER, "CY", 12.8, 290, 36.05, 14.90),
                buildVessel("247100007", "F/V San Marco", Vessel.VesselType.FISHING, "IT", 6.8, 45, 37.65, 12.10),
                buildVessel("247100008", "MV Tirreno Cargo", Vessel.VesselType.CARGO, "PA", 13.4, 170, 39.10, 14.60),
                buildVessel("247100009", "MT Siracusa Oil", Vessel.VesselType.TANKER, "IT", 10.9, 15, 36.65, 15.65),
                buildVessel("247100010", "MV Valletta Link", Vessel.VesselType.CARGO, "MT", 17.2, 350, 35.60, 14.20),
                buildVessel("247100011", "F/V Mazara Blu", Vessel.VesselType.FISHING, "IT", 8.2, 300, 37.35, 12.25),
                buildVessel("247100012", "MV Aegean Bridge", Vessel.VesselType.CARGO, "GR", 14.8, 260, 38.45, 17.30));

        int limit = Math.min(initialVesselCount, baseFleet.size());
        List<Vessel> toSave = new ArrayList<>(baseFleet.subList(0, limit));
        vesselRepository.saveAll(toSave);
        log.info("✅ Seeded {} maritime vessels in Central Mediterranean", toSave.size());
    }

    /**
     * Loop principale del simulatore: parte dopo 2s dal boot e gira ogni secondo
     * (rate-ms).
     * Muove i vettori, verifica il geofencing PostGIS e trasmette su WebSocket
     * STOMP.
     */
    @Scheduled(initialDelay = 2000, fixedRateString = "${aegis.simulation.rate-ms:1000}")
    @Transactional
    public void simulateMovementAndBroadcast() {
        List<Vessel> vessels = vesselRepository.findAll();
        if (vessels.isEmpty()) {
            return;
        }

        List<TacticalAlertDto> activeAlerts = new ArrayList<>();

        for (Vessel vessel : vessels) {
            if (vessel.getSpeedKnots() > 0.1) {
                advanceVesselPosition(vessel);
            }

            // Controlla se la nave ha violato una zona interdetta su PostGIS
            geofencingService.evaluateVesselPosition(vessel).ifPresentOrElse(
                    alert -> {
                        // Le motovedette militari sono autorizzate dentro le zone di difesa
                        if (vessel.getType() != Vessel.VesselType.MILITARY_PATROL
                                && vessel.getStatus() != Vessel.VesselStatus.INTERCEPTED) {
                            vessel.setStatus(Vessel.VesselStatus.HOSTILE);
                            activeAlerts.add(alert);
                        }
                    },
                    () -> {
                        // Se esce dalla zona vietata, torna a stato NORMAL (ma preserva SUSPICIOUS /
                        // INTERCEPTED)
                        if (vessel.getStatus() == Vessel.VesselStatus.HOSTILE) {
                            vessel.setStatus(Vessel.VesselStatus.NORMAL);
                        }
                    });
        }

        vesselRepository.saveAll(vessels);

        // Broadcast real-time via WebSocket STOMP
        List<VesselDto> payload = vessels.stream().map(VesselDto::of).toList();
        messagingTemplate.convertAndSend("/topic/vessels", payload);

        for (TacticalAlertDto alert : activeAlerts) {
            messagingTemplate.convertAndSend("/topic/alerts", alert);
        }
    }

    @Transactional(readOnly = true)
    public List<VesselDto> getAllVessels() {
        return vesselRepository.findAll().stream()
                .map(VesselDto::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public VesselDto getVesselById(Long id) {
        return vesselRepository.findById(id)
                .map(VesselDto::of)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Nave non trovata con id: " + id));
    }

    // ── METODI REGIA DEMO (usati dal cassetto Demo in Angular ai colloqui) ──

    /**
     * Regia Demo 1: Aggiunge 3 nuove navi mercantili in acque aperte.
     */
    @Transactional
    public List<VesselDto> spawnExtraTraffic() {
        List<Vessel> spawned = new ArrayList<>();
        Vessel.VesselType[] civilTypes = {
                Vessel.VesselType.CARGO, Vessel.VesselType.TANKER, Vessel.VesselType.FISHING
        };
        String[] flags = { "IT", "MT", "GR", "FR", "ES" };

        for (int i = 0; i < 3; i++) {
            String mmsi = generateUniqueMmsi("247");
            double lat = random.nextDouble(37.60, 38.80);
            double lon = random.nextDouble(13.20, 14.80);
            Vessel v = buildVessel(
                    mmsi,
                    "MV Extra-" + mmsi.substring(5),
                    civilTypes[random.nextInt(civilTypes.length)],
                    flags[random.nextInt(flags.length)],
                    random.nextDouble(9.0, 18.0),
                    random.nextDouble(0.0, 359.0),
                    lat,
                    lon);
            spawned.add(v);
        }

        List<Vessel> saved = vesselRepository.saveAll(spawned);
        log.info("🚢 Demo: aggiunte {} nuove navi al traffico", saved.size());
        return saved.stream().map(VesselDto::of).toList();
    }

    /**
     * Regia Demo 2: Inietta un vettore ostile direttamente dentro la Zona Rossa
     * (Stretto di Sicilia) per innescare subito l'allarme PostGIS.
     */
    @Transactional
    public VesselDto simulateZoneIntrusion() {
        Point targetPoint = restrictedZoneRepository.findAll().stream()
                .filter(z -> z.getRiskLevel() == RestrictedZone.RiskLevel.CRITICAL_DEFENSE)
                .findFirst()
                .map(z -> z.getArea().getCentroid())
                .orElseGet(() -> geofencingService.createPoint(36.35, 12.75));

        String mmsi = generateUniqueMmsi("999");
        Vessel intruder = Vessel.builder()
                .mmsi(mmsi)
                .name("Ghost Raider-" + mmsi.substring(6))
                .type(Vessel.VesselType.SUSPECT_VESSEL)
                .flag("UNKNOWN")
                .status(Vessel.VesselStatus.HOSTILE)
                .speedKnots(22.0)
                .headingDegrees(90.0)
                .location(geofencingService.createPoint(targetPoint.getY(), targetPoint.getX()))
                .build();

        Vessel saved = vesselRepository.save(intruder);
        geofencingService.evaluateVesselPosition(saved)
                .ifPresent(alert -> messagingTemplate.convertAndSend("/topic/alerts", alert));

        log.warn("🚨 Demo: simulata intrusione zona rossa da {}", saved.getName());
        return VesselDto.of(saved);
    }

    /**
     * Regia Demo 3: Simula un'avaria / spegnimento motori su una nave civile attiva
     * (velocità a 0 nodi, status SUSPICIOUS e alert immediato).
     */
    @Transactional
    public VesselDto simulateVesselDistress() {
        Vessel target = vesselRepository.findAll().stream()
                .filter(v -> v.getType() != Vessel.VesselType.MILITARY_PATROL
                        && v.getStatus() == Vessel.VesselStatus.NORMAL)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Nessuna nave civile in stato NORMAL disponibile per avaria"));

        target.setSpeedKnots(0.0);
        target.setStatus(Vessel.VesselStatus.SUSPICIOUS);
        Vessel saved = vesselRepository.save(target);

        TacticalAlertDto distressAlert = new TacticalAlertDto(
                saved.getMmsi(),
                saved.getName(),
                "MAR MEDITERRANEO",
                RestrictedZone.RiskLevel.MONITORED,
                saved.getLocation().getY(),
                saved.getLocation().getX(),
                String.format("AVARIA / NAVE ALLA DERIVA: %s (MMSI %s) ferma a 0 nodi", saved.getName(),
                        saved.getMmsi()),
                LocalDateTime.now());
        messagingTemplate.convertAndSend("/topic/alerts", distressAlert);

        log.warn("⚠️ Demo: simulata avaria su {}", saved.getName());
        return VesselDto.of(saved);
    }

    /**
     * Risolve un'emergenza o un'intrusione al completamento di una missione:
     * - se dentro una zona interdetta PostGIS, scorta la nave in acque sicure fuori
     * dal poligono;
     * - se ferma in avaria, ripristina i motori a velocità di crociera;
     * - riporta lo stato a NORMAL (verde) e trasmette subito l'aggiornamento su
     * STOMP.
     */
    @Transactional
    public VesselDto resolveVessel(Long id) {
        Vessel vessel = vesselRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Nave non trovata con id: " + id));

        if (geofencingService.evaluateVesselPosition(vessel).isPresent()) {
            double currentLat = vessel.getLocation().getY();
            double currentLon = vessel.getLocation().getX();
            // Se vicino al bordo nord (es. Golfo di Taranto), scorta verso sud; altrimenti
            // verso nord
            boolean escortSouth = currentLat > 39.0;
            double safeLat = escortSouth ? currentLat - 0.55 : currentLat + 0.55;
            vessel.setLocation(geofencingService.createPoint(safeLat, currentLon));
            vessel.setHeadingDegrees(escortSouth ? 180.0 : 0.0);
        }

        vessel.setStatus(Vessel.VesselStatus.NORMAL);
        if (vessel.getSpeedKnots() < 1.0) {
            vessel.setSpeedKnots(12.5);
        }

        Vessel saved = vesselRepository.save(vessel);

        List<VesselDto> payload = vesselRepository.findAll().stream()
                .map(VesselDto::of)
                .toList();
        messagingTemplate.convertAndSend("/topic/vessels", payload);

        log.info("✅ Risoluzione completata per {} (MMSI {}): stato NORMAL, velocità {} kn",
                saved.getName(), saved.getMmsi(), saved.getSpeedKnots());
        return VesselDto.of(saved);
    }

    // ── HELPER PRIVATI ──────────────────────────────────────────────────────

    private void advanceVesselPosition(Vessel vessel) {
        double currentLat = vessel.getLocation().getY();
        double currentLon = vessel.getLocation().getX();

        // 1 nodo = 1.852 km/h -> convertito in km/sec moltiplicati per scala visiva
        // demo
        double distanceKm = (vessel.getSpeedKnots() * 1.852 / 3600.0) * SIMULATION_SPEED_MULTIPLIER;
        double headingRad = Math.toRadians(vessel.getHeadingDegrees());

        double deltaLat = (distanceKm / 111.32) * Math.cos(headingRad);
        double deltaLon = (distanceKm / (111.32 * Math.cos(Math.toRadians(currentLat)))) * Math.sin(headingRad);

        double newLat = currentLat + deltaLat;
        double newLon = currentLon + deltaLon;
        double newHeading = (vessel.getHeadingDegrees() + random.nextDouble(-2.0, 2.0) + 360.0) % 360.0;

        // Rimbalzo se raggiunge i margini del riquadro operativo Mediterraneo
        if (newLat < MIN_LAT || newLat > MAX_LAT || newLon < MIN_LON || newLon > MAX_LON) {
            newLat = Math.max(MIN_LAT, Math.min(MAX_LAT, newLat));
            newLon = Math.max(MIN_LON, Math.min(MAX_LON, newLon));
            newHeading = (newHeading + 180.0) % 360.0;
        }

        vessel.setHeadingDegrees(newHeading);
        vessel.setLocation(geofencingService.createPoint(newLat, newLon));
    }

    private Vessel buildVessel(String mmsi, String name, Vessel.VesselType type, String flag,
            double speedKnots, double headingDegrees, double lat, double lon) {
        return Vessel.builder()
                .mmsi(mmsi)
                .name(name)
                .type(type)
                .flag(flag)
                .status(Vessel.VesselStatus.NORMAL)
                .speedKnots(speedKnots)
                .headingDegrees(headingDegrees)
                .location(geofencingService.createPoint(lat, lon))
                .build();
    }

    private String generateUniqueMmsi(String prefix) {
        String candidate;
        do {
            candidate = prefix + (100000 + random.nextInt(899999));
        } while (vesselRepository.existsByMmsi(candidate));
        return candidate;
    }
}