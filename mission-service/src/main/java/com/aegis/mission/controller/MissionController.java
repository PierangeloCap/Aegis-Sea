package com.aegis.mission.controller;

import com.aegis.mission.dto.AssetDto;
import com.aegis.mission.dto.InterceptRequest;
import com.aegis.mission.dto.MissionDto;
import com.aegis.mission.dto.UpdateMissionStatusRequest;
import com.aegis.mission.entity.Asset;
import com.aegis.mission.entity.Mission;
import com.aegis.mission.service.MissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MissionController {

    private static final String ROLE_COMMANDER = "COMMANDER";

    private final MissionService missionService;

    /**
     * Autorizza e lancia una nuova missione di intercettazione/soccorso.
     * Endpoint protetto: riservato esclusivamente al ruolo COMMANDER.
     */
    @PostMapping("/missions/intercept")
    public ResponseEntity<MissionDto> intercept(
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @Valid @RequestBody InterceptRequest request) {

        requireCommanderRole(userRole);
        if (userId == null || userEmail == null || userEmail.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Identità utente mancante negli header di richiesta");
        }

        MissionDto created = missionService.dispatchInterception(request, userId, userEmail);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Elenca tutte le missioni (opzionalmente filtrate per ?status=AUTHORIZED).
     */
    @GetMapping("/missions")
    public ResponseEntity<List<MissionDto>> getAllMissions(
            @RequestParam(required = false) Mission.MissionStatus status) {
        return ResponseEntity.ok(missionService.getAllMissions(status));
    }

    /**
     * Dettaglio singola missione per ID.
     */
    @GetMapping("/missions/{id}")
    public ResponseEntity<MissionDto> getMissionById(@PathVariable Long id) {
        return ResponseEntity.ok(missionService.getMissionById(id));
    }

    /**
     * Aggiorna lo stato di una missione (es. AUTHORIZED -> IN_PROGRESS ->
     * COMPLETED/ABORTED).
     * Endpoint protetto: riservato esclusivamente al ruolo COMMANDER.
     */
    @PutMapping("/missions/{id}/status")
    public ResponseEntity<MissionDto> updateMissionStatus(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Role", required = false) String userRole,
            @Valid @RequestBody UpdateMissionStatusRequest request) {

        requireCommanderRole(userRole);
        return ResponseEntity.ok(missionService.updateMissionStatus(id, request));
    }

    /**
     * Elenca gli asset tattici (opzionalmente filtrati per ?status=AVAILABLE).
     */
    @GetMapping("/assets")
    public ResponseEntity<List<AssetDto>> getAssets(
            @RequestParam(required = false) Asset.AssetStatus status) {
        return ResponseEntity.ok(missionService.getAssets(status));
    }

    private void requireCommanderRole(String userRole) {
        if (userRole == null || userRole.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Autenticazione richiesta: header X-User-Role mancante");
        }
        if (!ROLE_COMMANDER.equalsIgnoreCase(userRole.trim())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Accesso negato: operazione riservata esclusivamente al ruolo COMMANDER");
        }
    }
}