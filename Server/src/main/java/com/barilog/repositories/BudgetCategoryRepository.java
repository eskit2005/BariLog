package com.barilog.repositories;

import com.barilog.entities.BudgetCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BudgetCategoryRepository extends JpaRepository<BudgetCategory, Long> {

    List<BudgetCategory> findByBuildingIdOrderByIsDefaultDescNameAsc(Long buildingId);

    List<BudgetCategory> findByBuildingIdAndIsActiveTrueOrderByIsDefaultDescNameAsc(Long buildingId);

    boolean existsByBuildingIdAndNameIgnoreCase(Long buildingId, String name);

    boolean existsByBuildingIdAndNameIgnoreCaseAndIdNot(Long buildingId, String name, Long id);

    Optional<BudgetCategory> findByBuildingIdAndNameIgnoreCase(Long buildingId, String name);
}
