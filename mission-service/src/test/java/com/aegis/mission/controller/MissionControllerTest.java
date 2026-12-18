package com.aegis.mission.controller;

import com.aegis.mission.dto.AssetDto;
import com.aegis.mission.dto.MissionDto;
import com.aegis.mission.entity.Asset;
import com.aegis.mission.entity.Mission;
import com.aegis.mission.service.MissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MissionController.class)
class MissionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MissionService missionService;

    private MissionDto sampleMission(Mission.MissionStatus status, Asset.AssetStatus assetStatus) {
        AssetDto asset = new AssetDto(
                5L, "UAV-PRED-01", "Drone MQ-9", Asset.AssetType.MARITIME_DRONE,
                assetStatus, "Sigonella (CT)", 200.0, LocalDateTime.now());
        return new MissionDto(
                1L, "MSN-20261218-ABC123", 99L, "247000111", "MV SHADOW",
                Mission.MissionType.INTERCEPTION, Mission.MissionPriority.HIGH, status,
                asset, 1L, "cmd@aegis.mil", "Intrusione", LocalDateTime.now(), LocalDateTime.now());
    }

    @Test
    void interceptShouldReturn201WhenCommander() throws Exception {
        when(missionService.dispatchInterception(any(), eq(1L), eq("cmd@aegis.mil")))
                .thenReturn(sampleMission(Mission.MissionStatus.AUTHORIZED, Asset.AssetStatus.DEPLOYED));

        mockMvc.perform(post("/api/missions/intercept")
                .header("X-User-Role", "COMMANDER")
                .header("X-User-Id", "1")
                .header("X-User-Email", "cmd@aegis.mil")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "targetVesselId": 99,
                          "targetVesselMmsi": "247000111",
                          "targetVesselName": "MV SHADOW",
                          "notes": "Intrusione"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.missionCode").value("MSN-20261218-ABC123"))
                .andExpect(jsonPath("$.status").value("AUTHORIZED"))
                .andExpect(jsonPath("$.asset.callsign").value("UAV-PRED-01"));
    }

    @Test
    void interceptShouldReturn403WhenOperator() throws Exception {
        mockMvc.perform(post("/api/missions/intercept")
                .header("X-User-Role", "OPERATOR")
                .header("X-User-Id", "2")
                .header("X-User-Email", "op@aegis.mil")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "targetVesselId": 99,
                          "targetVesselMmsi": "247000111",
                          "targetVesselName": "MV SHADOW"
                        }
                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(missionService, never()).dispatchInterception(any(), any(), any());
    }

    @Test
    void interceptShouldReturn401WhenRoleHeaderMissing() throws Exception {
        mockMvc.perform(post("/api/missions/intercept")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "targetVesselId": 99,
                          "targetVesselMmsi": "247000111",
                          "targetVesselName": "MV SHADOW"
                        }
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verify(missionService, never()).dispatchInterception(any(), any(), any());
    }

    @Test
    void interceptShouldReturn400WithFieldsWhenPayloadInvalid() throws Exception {
        mockMvc.perform(post("/api/missions/intercept")
                .header("X-User-Role", "COMMANDER")
                .header("X-User-Id", "1")
                .header("X-User-Email", "cmd@aegis.mil")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "targetVesselMmsi": "",
                          "targetVesselName": ""
                        }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fields.targetVesselId").exists())
                .andExpect(jsonPath("$.fields.targetVesselMmsi").exists())
                .andExpect(jsonPath("$.fields.targetVesselName").exists());
    }

    @Test
    void interceptShouldReturn409WhenConflict() throws Exception {
        when(missionService.dispatchInterception(any(), eq(1L), eq("cmd@aegis.mil")))
                .thenThrow(new IllegalStateException("Esiste già una missione attiva"));

        mockMvc.perform(post("/api/missions/intercept")
                .header("X-User-Role", "COMMANDER")
                .header("X-User-Id", "1")
                .header("X-User-Email", "cmd@aegis.mil")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "targetVesselId": 99,
                          "targetVesselMmsi": "247000111",
                          "targetVesselName": "MV SHADOW"
                        }
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getMissionByIdShouldReturn404WhenNotFound() throws Exception {
        when(missionService.getMissionById(999L))
                .thenThrow(new NoSuchElementException("Missione non trovata con ID: 999"));

        mockMvc.perform(get("/api/missions/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateMissionStatusShouldReturn403WhenOperator() throws Exception {
        mockMvc.perform(put("/api/missions/1/status")
                .header("X-User-Role", "OPERATOR")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "status": "COMPLETED"
                        }
                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(missionService, never()).updateMissionStatus(any(), any());
    }

    @Test
    void updateMissionStatusShouldReturn200WhenCommander() throws Exception {
        when(missionService.updateMissionStatus(eq(1L), any()))
                .thenReturn(sampleMission(Mission.MissionStatus.COMPLETED, Asset.AssetStatus.AVAILABLE));

        mockMvc.perform(put("/api/missions/1/status")
                .header("X-User-Role", "COMMANDER")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "status": "COMPLETED",
                          "notes": "Chiusa"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.asset.status").value("AVAILABLE"));
    }

    @Test
    void getAssetsShouldReturn200WithList() throws Exception {
        AssetDto asset = new AssetDto(
                1L, "CP-940", "Dattilo", Asset.AssetType.PATROL_VESSEL,
                Asset.AssetStatus.AVAILABLE, "Augusta (SR)", 20.0, LocalDateTime.now());
        when(missionService.getAssets(null)).thenReturn(List.of(asset));

        mockMvc.perform(get("/api/assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].callsign").value("CP-940"));
    }
}