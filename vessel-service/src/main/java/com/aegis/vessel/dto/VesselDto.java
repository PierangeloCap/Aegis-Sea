package com.aegis.vessel.dto;

import com.aegis.vessel.entity.Vessel;

import java.time.LocalDateTime;

public record VesselDto(
        Long id,
        String mmsi,
        String name,
        Vessel.VesselType type,
        String flag,
        Vessel.VesselStatus status,
        double speedKnots,
        double headingDegrees,
        double latitude,
        double longitude,
        LocalDateTime lastUpdated) {
    /**
     * Mapping manuale Entity -> DTO.
     * In JTS Point: getY() = Latitudine, getX() = Longitudine.
     */
    public static VesselDto of(Vessel vessel) {
        return new VesselDto(
                vessel.getId(),
                vessel.getMmsi(),
                vessel.getName(),
                vessel.getType(),
                vessel.getFlag(),
                vessel.getStatus(),
                vessel.getSpeedKnots(),
                vessel.getHeadingDegrees(),
                vessel.getLocation().getY(),
                vessel.getLocation().getX(),
                vessel.getLastUpdated());
    }
}