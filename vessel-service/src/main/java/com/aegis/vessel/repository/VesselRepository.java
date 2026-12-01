package com.aegis.vessel.repository;

import com.aegis.vessel.entity.Vessel;
import org.locationtech.jts.geom.Geometry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VesselRepository extends JpaRepository<Vessel, Long> {

    Optional<Vessel> findByMmsi(String mmsi);

    boolean existsByMmsi(String mmsi);

    List<Vessel> findByStatus(Vessel.VesselStatus status);

    List<Vessel> findByType(Vessel.VesselType type);

    /**
     * Query Spaziale PostGIS via Hibernate Spatial:
     * Restituisce tutte le navi la cui posizione si trova dentro una data
     * geometria.
     */
    @Query("SELECT v FROM Vessel v WHERE st_within(v.location, :boundary) = true")
    List<Vessel> findVesselsWithinArea(@Param("boundary") Geometry boundary);
}