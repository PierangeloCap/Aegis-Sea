package com.aegis.mission.service;

import com.aegis.mission.dto.AssetDto;
import com.aegis.mission.dto.InterceptRequest;
import com.aegis.mission.dto.MissionDto;
import com.aegis.mission.dto.UpdateMissionStatusRequest;
import com.aegis.mission.entity.Asset;
import com.aegis.mission.entity.Mission;
import com.aegis.mission.repository.AssetRepository;
import com.aegis.mission.repository.MissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MissionService {

    private static final List<Mission.MissionStatus> ACTIVE_STATUSES = List.of(
            Mission.MissionStatus.AUTHORIZED,
            Mission.MissionStatus.IN_PROGRESS);

    private final MissionRepository missionRepository;
    private final AssetRepository assetRepository;

    /**
     * Popola la flotta tattica iniziale su ops_db all'avvio se la tabella assets è
     * vuota.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void initDefaultAssets() {
        if (assetRepository.count() > 0) {
            return;
        }

        List<Asset> defaultAssets = List.of(
                Asset.builder()
                        .callsign("CP-940")
                        .name("Pattugliatore d'Altura Dattilo")
                        .type(Asset.AssetType.PATROL_VESSEL)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Augusta (SR)")
                        .maxSpeedKnots(20.0)
                        .build(),
                Asset.builder()
                        .callsign("CP-941")
                        .name("Pattugliatore d'Altura Diciotti")
                        .type(Asset.AssetType.PATROL_VESSEL)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Lampedusa (AG)")
                        .maxSpeedKnots(20.0)
                        .build(),
                Asset.builder()
                        .callsign("MM-EH101-01")
                        .name("Elicottero AW101 Merlin SAR")
                        .type(Asset.AssetType.HELICOPTER)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Catania Maristaeli")
                        .maxSpeedKnots(150.0)
                        .build(),
                Asset.builder()
                        .callsign("MM-SH90-02")
                        .name("Elicottero NH90 NFH Intercettore")
                        .type(Asset.AssetType.HELICOPTER)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Sigonella (CT)")
                        .maxSpeedKnots(162.0)
                        .build(),
                Asset.builder()
                        .callsign("UAV-PRED-01")
                        .name("Drone Ricognizione Marittima MQ-9")
                        .type(Asset.AssetType.MARITIME_DRONE)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Sigonella (CT)")
                        .maxSpeedKnots(200.0)
                        .build(),
                Asset.builder()
                        .callsign("ITS-F590")
                        .name("Fregata FREMM Carlo Bergamini")
                        .type(Asset.AssetType.FRIGATE)
                        .status(Asset.AssetStatus.AVAILABLE)
                        .baseLocation("Taranto (TA)")
                        .maxSpeedKnots(27.0)
                        .build());

        assetRepository.saveAll(defaultAssets);
        log.info("Inizializzati {} asset tattici di default su ops_db", defaultAssets.size());
    }

    @Transactional
    public MissionDto dispatchInterception(InterceptRequest request, Long commanderUserId, String commanderEmail) {
        if (missionRepository.existsByTargetVesselIdAndStatusIn(request.targetVesselId(), ACTIVE_STATUSES)) {
            throw new IllegalStateException(
                    "Esiste già una missione attiva per il vettore " + request.targetVesselName()
                            + " (ID: " + request.targetVesselId() + ")");
        }

        Asset asset = resolveAvailableAsset(request.assetId());
        asset.setStatus(Asset.AssetStatus.DEPLOYED);
        assetRepository.save(asset);

        Mission mission = Mission.builder()
                .missionCode(generateMissionCode())
                .targetVesselId(request.targetVesselId())
                .targetVesselMmsi(request.targetVesselMmsi())
                .targetVesselName(request.targetVesselName())
                .type(request.type() != null ? request.type() : Mission.MissionType.INTERCEPTION)
                .priority(request.priority() != null ? request.priority() : Mission.MissionPriority.HIGH)
                .status(Mission.MissionStatus.AUTHORIZED)
                .asset(asset)
                .authorizedByUserId(commanderUserId)
                .authorizedByEmail(commanderEmail)
                .notes(request.notes())
                .build();

        Mission saved = missionRepository.save(mission);
        log.info("Missione {} autorizzata da {} con asset {} su vettore {}",
                saved.getMissionCode(), commanderEmail, asset.getCallsign(), saved.getTargetVesselName());

        return MissionDto.of(saved);
    }

    @Transactional(readOnly = true)
    public List<MissionDto> getAllMissions(Mission.MissionStatus status) {
        List<Mission> missions = (status != null)
                ? missionRepository.findByStatusOrderByCreatedAtDesc(status)
                : missionRepository.findAllByOrderByCreatedAtDesc();

        return missions.stream()
                .map(MissionDto::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public MissionDto getMissionById(Long id) {
        Mission mission = missionRepository.findWithAssetById(id)
                .orElseThrow(() -> new NoSuchElementException("Missione non trovata con ID: " + id));
        return MissionDto.of(mission);
    }

    @Transactional(readOnly = true)
    public List<AssetDto> getAssets(Asset.AssetStatus status) {
        List<Asset> assets = (status != null)
                ? assetRepository.findByStatus(status)
                : assetRepository.findAll();

        return assets.stream()
                .map(AssetDto::of)
                .toList();
    }

    @Transactional
    public MissionDto updateMissionStatus(Long missionId, UpdateMissionStatusRequest request) {
        Mission mission = missionRepository.findWithAssetById(missionId)
                .orElseThrow(() -> new NoSuchElementException("Missione non trovata con ID: " + missionId));

        validateStatusTransition(mission.getStatus(), request.status());

        mission.setStatus(request.status());
        if (request.notes() != null && !request.notes().isBlank()) {
            mission.setNotes(request.notes());
        }

        // Se la missione entra in uno stato terminale, l'asset torna subito disponibile
        if (isTerminalStatus(request.status())) {
            Asset asset = mission.getAsset();
            asset.setStatus(Asset.AssetStatus.AVAILABLE);
            assetRepository.save(asset);
            log.info("Asset {} rilasciato (AVAILABLE) alla chiusura della missione {}",
                    asset.getCallsign(), mission.getMissionCode());
        }

        Mission saved = missionRepository.save(mission);
        return MissionDto.of(saved);
    }

    private Asset resolveAvailableAsset(Long assetId) {
        if (assetId != null) {
            Asset asset = assetRepository.findById(assetId)
                    .orElseThrow(() -> new NoSuchElementException("Asset non trovato con ID: " + assetId));
            if (asset.getStatus() != Asset.AssetStatus.AVAILABLE) {
                throw new IllegalStateException(
                        "Asset " + asset.getCallsign() + " non disponibile (stato attuale: " + asset.getStatus() + ")");
            }
            return asset;
        }

        return assetRepository.findFirstByStatusOrderByMaxSpeedKnotsDesc(Asset.AssetStatus.AVAILABLE)
                .orElseThrow(() -> new IllegalStateException("Nessun asset tattico disponibile per il dispiegamento"));
    }

    private void validateStatusTransition(Mission.MissionStatus current, Mission.MissionStatus next) {
        if (isTerminalStatus(current)) {
            throw new IllegalStateException(
                    "Impossibile modificare una missione già in stato terminale: " + current);
        }
        if (current == Mission.MissionStatus.IN_PROGRESS && next == Mission.MissionStatus.AUTHORIZED) {
            throw new IllegalStateException(
                    "Transizione di stato non valida: da IN_PROGRESS non si può tornare ad AUTHORIZED");
        }
    }

    private boolean isTerminalStatus(Mission.MissionStatus status) {
        return status == Mission.MissionStatus.COMPLETED || status == Mission.MissionStatus.ABORTED;
    }

    private String generateMissionCode() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "MSN-" + datePart + "-" + randomPart;
    }
}