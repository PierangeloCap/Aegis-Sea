package com.aegis.mission.dto;

import com.aegis.mission.entity.Mission;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateMissionStatusRequest(

        @NotNull(message = "Il nuovo stato della missione è obbligatorio") Mission.MissionStatus status,

        @Size(max = 500, message = "Le note non possono superare i 500 caratteri") String notes) {
}