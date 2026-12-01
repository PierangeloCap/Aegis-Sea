package com.aegis.vessel.controller;

import com.aegis.vessel.dto.RestrictedZoneDto;
import com.aegis.vessel.dto.VesselDto;
import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;
import com.aegis.vessel.service.GeofencingService;
import com.aegis.vessel.service.VesselSimulatorService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(VesselController.class)
class VesselControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VesselSimulatorService vesselSimulatorService;

    @MockitoBean
    private GeofencingService geofencingService;

    @Test
    void getAllVesselsShouldReturn200AndList() throws Exception {
        VesselDto dto = new VesselDto(1L, "247001001", "ITS Nave Cassiopea",
                Vessel.VesselType.MILITARY_PATROL, "IT", Vessel.VesselStatus.NORMAL,
                18.0, 135.0, 36.75, 12.60, LocalDateTime.now());

        when(vesselSimulatorService.getAllVessels()).thenReturn(List.of(dto));

        mockMvc.perform(get("/api/vessels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mmsi").value("247001001"))
                .andExpect(jsonPath("$[0].name").value("ITS Nave Cassiopea"));
    }

    @Test
    void getVesselByIdShouldReturn404WhenNotFound() throws Exception {
        when(vesselSimulatorService.getVesselById(999L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Nave non trovata"));

        mockMvc.perform(get("/api/vessels/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getAllRestrictedZonesShouldReturn200() throws Exception {
        RestrictedZoneDto zone = new RestrictedZoneDto(
                1L, "Zona Militare", "Test", RestrictedZone.RiskLevel.CRITICAL_DEFENSE,
                List.of(new double[] { 36.15, 12.40 }));
        when(geofencingService.getAllZones()).thenReturn(List.of(zone));

        mockMvc.perform(get("/api/zones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Zona Militare"))
                .andExpect(jsonPath("$[0].riskLevel").value("CRITICAL_DEFENSE"));
    }

    @Test
    void simulateIntrusionShouldReturn201AndHostileVessel() throws Exception {
        VesselDto intruder = new VesselDto(99L, "999123456", "Ghost Raider-456",
                Vessel.VesselType.SUSPECT_VESSEL, "UNKNOWN", Vessel.VesselStatus.HOSTILE,
                22.0, 90.0, 36.35, 12.75, LocalDateTime.now());
        when(vesselSimulatorService.simulateZoneIntrusion()).thenReturn(intruder);

        mockMvc.perform(post("/api/demo/intrusion"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("HOSTILE"))
                .andExpect(jsonPath("$.type").value("SUSPECT_VESSEL"));
    }

    @Test
    void simulateDistressShouldReturn200AndSuspiciousVessel() throws Exception {
        VesselDto distressed = new VesselDto(2L, "247100001", "MSC Mediterraneo",
                Vessel.VesselType.CARGO, "IT", Vessel.VesselStatus.SUSPICIOUS,
                0.0, 110.0, 38.30, 13.90, LocalDateTime.now());
        when(vesselSimulatorService.simulateVesselDistress()).thenReturn(distressed);

        mockMvc.perform(post("/api/demo/distress"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.speedKnots").value(0.0))
                .andExpect(jsonPath("$.status").value("SUSPICIOUS"));
    }
}