package com.aegis.vessel.dto;

import com.aegis.vessel.entity.RestrictedZone;
import com.aegis.vessel.entity.Vessel;

import java.time.LocalDateTime;

public record TacticalAlertDto(
        String vesselMmsi,
        String vesselName,
        String zoneName,
        RestrictedZone.RiskLevel riskLevel,
        double latitude,
        double longitude,
        String message,
        LocalDateTime timestamp) {
    public static TacticalAlertDto of(Vessel vessel, RestrictedZone zone, String message) {
        return new TacticalAlertDto(
                vessel.getMmsi(),
                vessel.getName(),
                zone.getName(),
                zone.getRiskLevel(),
                vessel.getLocation().getY(),
                vessel.getLocation().getX(),
                message,
                LocalDateTime.now());
    }
}