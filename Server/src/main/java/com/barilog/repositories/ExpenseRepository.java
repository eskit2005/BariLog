package com.barilog.repositories;

import com.barilog.entities.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    List<Expense> findByBuildingIdOrderByExpenseDateDescIdDesc(Long buildingId);

    List<Expense> findByBuildingIdAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
            Long buildingId,
            LocalDate startDate,
            LocalDate endDate
    );

    List<Expense> findByBuildingIdAndCategoryIdAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
            Long buildingId,
            Long categoryId,
            LocalDate startDate,
            LocalDate endDate
    );

    boolean existsByCategoryId(Long categoryId);
}
