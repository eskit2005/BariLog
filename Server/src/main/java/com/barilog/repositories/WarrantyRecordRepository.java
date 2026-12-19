package com.barilog.repositories;

import com.barilog.entities.WarrantyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WarrantyRecordRepository extends JpaRepository<WarrantyRecord, Long> {

    List<WarrantyRecord> findByBuildingIdOrderByExpiryDateAscIdDesc(Long buildingId);

    List<WarrantyRecord> findByVendorIdOrderByExpiryDateAscIdDesc(Long vendorId);
}
