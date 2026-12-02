package com.barilog.repositories;

import com.barilog.entities.ResidentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ResidentProfileRepository extends JpaRepository<ResidentProfile, Long> {

    List<ResidentProfile> findByBuildingIdOrderByIdDesc(Long buildingId);

    Optional<ResidentProfile> findByResidentIdAndBuildingId(Long residentId, Long buildingId);

    boolean existsByResidentIdAndBuildingId(Long residentId, Long buildingId);
}
