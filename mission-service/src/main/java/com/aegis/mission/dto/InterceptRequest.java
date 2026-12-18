package com.aegis.mission.dto;

import com.aegis.mission.entity.Mission;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InterceptRequest(

        @NotNull(message = "L'ID della nave bersaglio è obbligatorio") Long targetVesselId,

        @NotBlank(message = "L'MMSI della nave bersaglio è obbligatorio") String targetVesselMmsi,

        @NotBlank(message = "Il nome della nave bersaglio è obbligatorio") String targetVesselName,

        // Opzionale: default INTERCEPTION
        Mission.MissionType type,

        // Opzionale: default HIGH
        Mission.MissionPriority priority,

        // Opzionale: se null viene assegnato automaticamente l'asset AVAILABLE più
        // veloce
        Long assetId,

        @Size(max = 500, message = "Le note non possono superare i 500 caratteri") String notes) {
}