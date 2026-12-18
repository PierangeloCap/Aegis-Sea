package com.aegis.mission.repository;

import com.aegis.mission.entity.Mission;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MissionRepository extends JpaRepository<Mission, Long> {

    @EntityGraph(attributePaths = "asset")
    List<Mission> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "asset")
    List<Mission> findByStatusOrderByCreatedAtDesc(Mission.MissionStatus status);

    @EntityGraph(attributePaths = "asset")
    Optional<Mission> findWithAssetById(Long id);

    boolean existsByTargetVesselIdAndStatusIn(Long targetVesselId, List<Mission.MissionStatus> statuses);
}