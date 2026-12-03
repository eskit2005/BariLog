package com.barilog.repositories;

import com.barilog.entities.BuildingReserveFund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BuildingReserveFundRepository extends JpaRepository<BuildingReserveFund, Long> {
    Optional<BuildingReserveFund> findByBuildingId(Long buildingId);
}
