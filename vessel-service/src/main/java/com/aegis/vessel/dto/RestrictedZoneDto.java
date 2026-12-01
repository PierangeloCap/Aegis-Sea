package com.aegis.vessel.dto;

import com.aegis.vessel.entity.RestrictedZone;

import java.util.Arrays;
import java.util.List;

public record RestrictedZoneDto(
        Long id,
        String name,
        String description,
        RestrictedZone.RiskLevel riskLevel,
        List<double[]> coordinates // Lista di [latitude, longitude] pronta per Leaflet L.polygon()
) {
    public static RestrictedZoneDto of(RestrictedZone zone) {
        List<double[]> leafletCoords = Arrays.stream(zone.getArea().getExteriorRing().getCoordinates())
                .map(c -> new double[] { c.getY(), c.getX() })
                .toList();

        return new RestrictedZoneDto(
                zone.getId(),
                zone.getName(),
                zone.getDescription(),
                zone.getRiskLevel(),
                leafletCoords);
    }
}