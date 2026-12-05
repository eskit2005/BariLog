package com.barilog.dtos.response;

import com.barilog.entities.BudgetPeriodType;

import java.math.BigDecimal;
import java.util.List;

public record BudgetOverviewResponse(
        Long buildingId,
        String buildingName,
        BudgetPeriodType periodType,
        String periodLabel,
        Integer budgetYear,
        Integer budgetMonth,
        BigDecimal totalAllocatedBudget,
        BigDecimal totalActualExpenditure,
        BigDecimal totalRemainingBudget,
        BigDecimal overallUtilizationPercent,
        BigDecimal totalAllocatedOverspending,
        int overBudgetCategoriesCount,
        int missingAllocationCategoriesCount,
        boolean hasWarnings,
        List<CategoryBudgetSummary> categorySummaries,
        List<MonthlyExpenditureSummary> monthlySummaries
) {
    public record CategoryBudgetSummary(
            Long categoryId,
            String categoryName,
            Boolean categoryActive,
            Boolean isDefault,
            boolean hasAllocation,
            BigDecimal allocatedAmount,
            BigDecimal actualExpenditure,
            BigDecimal remainingBudget,
            BigDecimal utilizationPercent,
            boolean overBudget,
            BigDecimal overspendingAmount,
            String warningType,
            String warningMessage
    ) {}

    public record MonthlyExpenditureSummary(
            int month,
            String monthKey,
            String label,
            BigDecimal totalExpenditure,
            long expenseCount
    ) {}
}
