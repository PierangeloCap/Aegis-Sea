package com.aegis.vessel.repository;

import com.aegis.vessel.entity.RestrictedZone;
import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RestrictedZoneRepository extends JpaRepository<RestrictedZone, Long> {

    Optional<RestrictedZone> findByName(String name);

    /**
     * Query di Geofencing:
     * Restituisce le zone interdette che contengono il punto GPS di una nave.
     */
    @Query("SELECT z FROM RestrictedZone z WHERE st_contains(z.area, :location) = true")
    List<RestrictedZone> findZonesContainingPoint(@Param("location") Point location);
}