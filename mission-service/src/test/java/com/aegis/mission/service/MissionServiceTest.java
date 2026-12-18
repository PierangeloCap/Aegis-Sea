package com.aegis.mission.service;

import com.aegis.mission.dto.InterceptRequest;
import com.aegis.mission.dto.MissionDto;
import com.aegis.mission.dto.UpdateMissionStatusRequest;
import com.aegis.mission.entity.Asset;
import com.aegis.mission.entity.Mission;
import com.aegis.mission.repository.AssetRepository;
import com.aegis.mission.repository.MissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MissionServiceTest {

    @Mock
    private MissionRepository missionRepository;

    @Mock
    private AssetRepository assetRepository;

    @InjectMocks
    private MissionService missionService;

    @Captor
    private ArgumentCaptor<List<Asset>> assetsCaptor;

    @Test
    void initDefaultAssetsShouldSeedSixAssetsWhenEmpty() {
        when(assetRepository.count()).thenReturn(0L);

        missionService.initDefaultAssets();

        verify(assetRepository).saveAll(assetsCaptor.capture());
        assertThat(assetsCaptor.getValue()).hasSize(6);
        assertThat(assetsCaptor.getValue())
                .allMatch(asset -> asset.getStatus() == Asset.AssetStatus.AVAILABLE);
    }

    @Test
    void initDefaultAssetsShouldSkipWhenAlreadyPopulated() {
        when(assetRepository.count()).thenReturn(6L);

        missionService.initDefaultAssets();

        verify(assetRepository, never()).saveAll(anyList());
    }

    @Test
    void dispatchInterceptionShouldAutoAssignFastestAvailableAsset() {
        Asset drone = Asset.builder()
                .id(5L)
                .callsign("UAV-PRED-01")
                .name("Drone MQ-9")
                .type(Asset.AssetType.MARITIME_DRONE)
                .status(Asset.AssetStatus.AVAILABLE)
                .baseLocation("Sigonella (CT)")
                .maxSpeedKnots(200.0)
                .build();

        InterceptRequest request = new InterceptRequest(
                99L, "247000111", "MV SHADOW", null, null, null, "Intrusione zona critica");

        when(missionRepository.existsByTargetVesselIdAndStatusIn(eq(99L), anyList())).thenReturn(false);
        when(assetRepository.findFirstByStatusOrderByMaxSpeedKnotsDesc(Asset.AssetStatus.AVAILABLE))
                .thenReturn(Optional.of(drone));
        when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
        when(missionRepository.save(any(Mission.class))).thenAnswer(inv -> {
            Mission m = inv.getArgument(0);
            m.setId(10L);
            return m;
        });

        MissionDto result = missionService.dispatchInterception(request, 1L, "cmd@aegis.mil");

        assertThat(result.id()).isEqualTo(10L);
        assertThat(result.missionCode()).startsWith("MSN-");
        assertThat(result.type()).isEqualTo(Mission.MissionType.INTERCEPTION);
        assertThat(result.priority()).isEqualTo(Mission.MissionPriority.HIGH);
        assertThat(result.status()).isEqualTo(Mission.MissionStatus.AUTHORIZED);
        assertThat(result.asset().callsign()).isEqualTo("UAV-PRED-01");
        assertThat(result.asset().status()).isEqualTo(Asset.AssetStatus.DEPLOYED);
        assertThat(result.authorizedByEmail()).isEqualTo("cmd@aegis.mil");
    }

    @Test
    void dispatchInterceptionShouldThrowWhenActiveMissionAlreadyExists() {
        InterceptRequest request = new InterceptRequest(
                99L, "247000111", "MV SHADOW", null, null, null, null);

        when(missionRepository.existsByTargetVesselIdAndStatusIn(eq(99L), anyList())).thenReturn(true);

        assertThatThrownBy(() -> missionService.dispatchInterception(request, 1L, "cmd@aegis.mil"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Esiste già una missione attiva");

        verify(assetRepository, never()).save(any());
        verify(missionRepository, never()).save(any());
    }

    @Test
    void dispatchInterceptionShouldThrowWhenSelectedAssetIsDeployed() {
        Asset busyAsset = Asset.builder()
                .id(1L)
                .callsign("CP-940")
                .status(Asset.AssetStatus.DEPLOYED)
                .build();

        InterceptRequest request = new InterceptRequest(
                99L, "247000111", "MV SHADOW", null, null, 1L, null);

        when(missionRepository.existsByTargetVesselIdAndStatusIn(eq(99L), anyList())).thenReturn(false);
        when(assetRepository.findById(1L)).thenReturn(Optional.of(busyAsset));

        assertThatThrownBy(() -> missionService.dispatchInterception(request, 1L, "cmd@aegis.mil"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non disponibile");
    }

    @Test
    void dispatchInterceptionShouldThrowWhenSelectedAssetNotFound() {
        InterceptRequest request = new InterceptRequest(
                99L, "247000111", "MV SHADOW", null, null, 404L, null);

        when(missionRepository.existsByTargetVesselIdAndStatusIn(eq(99L), anyList())).thenReturn(false);
        when(assetRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> missionService.dispatchInterception(request, 1L, "cmd@aegis.mil"))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Asset non trovato");
    }

    @Test
    void updateMissionStatusShouldReleaseAssetWhenCompleted() {
        Asset deployedAsset = Asset.builder()
                .id(5L)
                .callsign("UAV-PRED-01")
                .name("Drone MQ-9")
                .type(Asset.AssetType.MARITIME_DRONE)
                .status(Asset.AssetStatus.DEPLOYED)
                .baseLocation("Sigonella (CT)")
                .maxSpeedKnots(200.0)
                .build();

        Mission mission = Mission.builder()
                .id(1L)
                .missionCode("MSN-20261218-ABC123")
                .targetVesselId(99L)
                .targetVesselMmsi("247000111")
                .targetVesselName("MV SHADOW")
                .type(Mission.MissionType.INTERCEPTION)
                .priority(Mission.MissionPriority.HIGH)
                .status(Mission.MissionStatus.AUTHORIZED)
                .asset(deployedAsset)
                .authorizedByUserId(1L)
                .authorizedByEmail("cmd@aegis.mil")
                .build();

        when(missionRepository.findWithAssetById(1L)).thenReturn(Optional.of(mission));
        when(assetRepository.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
        when(missionRepository.save(any(Mission.class))).thenAnswer(inv -> inv.getArgument(0));

        MissionDto updated = missionService.updateMissionStatus(
                1L, new UpdateMissionStatusRequest(Mission.MissionStatus.COMPLETED, "Obiettivo raggiunto"));

        assertThat(updated.status()).isEqualTo(Mission.MissionStatus.COMPLETED);
        assertThat(updated.notes()).isEqualTo("Obiettivo raggiunto");
        assertThat(updated.asset().status()).isEqualTo(Asset.AssetStatus.AVAILABLE);
        verify(assetRepository).save(deployedAsset);
    }

    @Test
    void updateMissionStatusShouldRejectTransitionFromTerminalState() {
        Mission completed = Mission.builder()
                .id(1L)
                .status(Mission.MissionStatus.COMPLETED)
                .build();

        when(missionRepository.findWithAssetById(1L)).thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> missionService.updateMissionStatus(
                1L, new UpdateMissionStatusRequest(Mission.MissionStatus.IN_PROGRESS, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("stato terminale");
    }

    @Test
    void updateMissionStatusShouldRejectBackwardTransitionFromInProgressToAuthorized() {
        Mission inProgress = Mission.builder()
                .id(1L)
                .status(Mission.MissionStatus.IN_PROGRESS)
                .build();

        when(missionRepository.findWithAssetById(1L)).thenReturn(Optional.of(inProgress));

        assertThatThrownBy(() -> missionService.updateMissionStatus(
                1L, new UpdateMissionStatusRequest(Mission.MissionStatus.AUTHORIZED, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Transizione di stato non valida");
    }
}