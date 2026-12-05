package com.barilog.repositories;

import com.barilog.entities.BudgetAllocation;
import com.barilog.entities.BudgetPeriodType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BudgetAllocationRepository extends JpaRepository<BudgetAllocation, Long> {

    List<BudgetAllocation> findByBuildingIdOrderByBudgetYearDescBudgetMonthDescCategoryNameAsc(Long buildingId);

    List<BudgetAllocation> findByBuildingIdAndPeriodTypeAndBudgetYearOrderByBudgetMonthAscCategoryNameAsc(
            Long buildingId,
            BudgetPeriodType periodType,
            Integer budgetYear
    );

    List<BudgetAllocation> findByBuildingIdAndPeriodTypeAndBudgetYearAndBudgetMonthOrderByCategoryNameAsc(
            Long buildingId,
            BudgetPeriodType periodType,
            Integer budgetYear,
            Integer budgetMonth
    );

    boolean existsByBuildingIdAndCategoryIdAndPeriodTypeAndBudgetYearAndBudgetMonth(
            Long buildingId,
            Long categoryId,
            BudgetPeriodType periodType,
            Integer budgetYear,
            Integer budgetMonth
    );

    boolean existsByBuildingIdAndCategoryIdAndPeriodTypeAndBudgetYearAndBudgetMonthIsNull(
            Long buildingId,
            Long categoryId,
            BudgetPeriodType periodType,
            Integer budgetYear
    );

    boolean existsByCategoryId(Long categoryId);
}
