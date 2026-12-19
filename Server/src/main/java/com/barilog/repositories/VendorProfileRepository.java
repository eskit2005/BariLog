package com.barilog.repositories;

import com.barilog.entities.VendorProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VendorProfileRepository extends JpaRepository<VendorProfile, Long> {

    List<VendorProfile> findByBuildingIdOrderByIsApprovedDescNameAsc(Long buildingId);

    boolean existsByBuildingIdAndNameIgnoreCase(Long buildingId, String name);

    boolean existsByBuildingIdAndNameIgnoreCaseAndIdNot(Long buildingId, String name, Long id);
}
