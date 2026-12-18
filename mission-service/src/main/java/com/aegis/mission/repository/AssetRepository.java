package com.aegis.mission.repository;

import com.aegis.mission.entity.Asset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {

    Optional<Asset> findByCallsign(String callsign);

    List<Asset> findByStatus(Asset.AssetStatus status);

    List<Asset> findByStatusAndType(Asset.AssetStatus status, Asset.AssetType type);

    Optional<Asset> findFirstByStatusOrderByMaxSpeedKnotsDesc(Asset.AssetStatus status);
}