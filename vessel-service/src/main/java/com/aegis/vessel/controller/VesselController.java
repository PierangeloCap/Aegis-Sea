package com.aegis.vessel.controller;

import com.aegis.vessel.dto.RestrictedZoneDto;
import com.aegis.vessel.dto.VesselDto;
import com.aegis.vessel.service.GeofencingService;
import com.aegis.vessel.service.VesselSimulatorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller REST del Vessel Service.
 * Nota: non aggiungiamo @CrossOrigin qui perché il CORS verrà gestito in modo
 * centralizzato sull'API Gateway (Passo 14), evitando header CORS duplicati nel
 * browser.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class VesselController {

    private final VesselSimulatorService vesselSimulatorService;
    private final GeofencingService geofencingService;

    @GetMapping("/vessels")
    public ResponseEntity<List<VesselDto>> getAllVessels() {
        return ResponseEntity.ok(vesselSimulatorService.getAllVessels());
    }

    @GetMapping("/vessels/{id}")
    public ResponseEntity<VesselDto> getVesselById(@PathVariable Long id) {
        return ResponseEntity.ok(vesselSimulatorService.getVesselById(id));
    }

    @PostMapping("/vessels/{id}/resolve")
    public ResponseEntity<VesselDto> resolveVessel(@PathVariable Long id) {
        return ResponseEntity.ok(vesselSimulatorService.resolveVessel(id));
    }

    @GetMapping("/zones")
    public ResponseEntity<List<RestrictedZoneDto>> getAllRestrictedZones() {
        return ResponseEntity.ok(geofencingService.getAllZones());
    }

    // ── ENDPOINT REGIA DEMO ─────────────────────────────────────────────────

    @PostMapping("/demo/traffic")
    public ResponseEntity<List<VesselDto>> spawnExtraTraffic() {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vesselSimulatorService.spawnExtraTraffic());
    }

    @PostMapping("/demo/intrusion")
    public ResponseEntity<VesselDto> simulateIntrusion() {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(vesselSimulatorService.simulateZoneIntrusion());
    }

    @PostMapping("/demo/distress")
    public ResponseEntity<VesselDto> simulateDistress() {
        return ResponseEntity.ok(vesselSimulatorService.simulateVesselDistress());
    }
}