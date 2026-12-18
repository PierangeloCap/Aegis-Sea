package com.aegis.mission.dto;

import com.aegis.mission.entity.Mission;

import java.time.LocalDateTime;

public record MissionDto(
        Long id,
        String missionCode,
        Long targetVesselId,
        String targetVesselMmsi,
        String targetVesselName,
        Mission.MissionType type,
        Mission.MissionPriority priority,
        Mission.MissionStatus status,
        AssetDto asset,
        Long authorizedByUserId,
        String authorizedByEmail,
        String notes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static MissionDto of(Mission mission) {
        return new MissionDto(
                mission.getId(),
                mission.getMissionCode(),
                mission.getTargetVesselId(),
                mission.getTargetVesselMmsi(),
                mission.getTargetVesselName(),
                mission.getType(),
                mission.getPriority(),
                mission.getStatus(),
                AssetDto.of(mission.getAsset()),
                mission.getAuthorizedByUserId(),
                mission.getAuthorizedByEmail(),
                mission.getNotes(),
                mission.getCreatedAt(),
                mission.getUpdatedAt());
    }
}