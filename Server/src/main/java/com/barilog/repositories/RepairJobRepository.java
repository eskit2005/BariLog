package com.barilog.repositories;

import com.barilog.entities.RepairJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RepairJobRepository extends JpaRepository<RepairJob, Long> {

    List<RepairJob> findByBuildingIdOrderByCreatedAtDescIdDesc(Long buildingId);
}
