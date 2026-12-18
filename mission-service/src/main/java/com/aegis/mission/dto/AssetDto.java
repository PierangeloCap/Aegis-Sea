package com.aegis.mission.dto;

import com.aegis.mission.entity.Asset;

import java.time.LocalDateTime;

public record AssetDto(
        Long id,
        String callsign,
        String name,
        Asset.AssetType type,
        Asset.AssetStatus status,
        String baseLocation,
        double maxSpeedKnots,
        LocalDateTime createdAt) {

    public static AssetDto of(Asset asset) {
        return new AssetDto(
                asset.getId(),
                asset.getCallsign(),
                asset.getName(),
                asset.getType(),
                asset.getStatus(),
                asset.getBaseLocation(),
                asset.getMaxSpeedKnots(),
                asset.getCreatedAt());
    }
}