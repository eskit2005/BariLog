package com.barilog.dtos.response;

import com.barilog.entities.FinancialEntryType;

import java.math.BigDecimal;
import java.util.List;

public record FinancialTransparencyResponse(
        Long buildingId,
        String buildingName,
        String period,
        String periodLabel,
        SummaryMetrics summary,
        ReserveFundResponse reserveFunds,
        OutstandingDuesSummary outstandingDues,
        List<MonthlyComparisonPoint> monthlyComparisons,
        List<CategoryBreakdownItem> categoryBreakdown,
        List<FinancialRecordResponse> approvedRecords
) {
    public record SummaryMetrics(
            BigDecimal approvedServiceChargeIncome,
            BigDecimal approvedOtherIncome,
            BigDecimal totalApprovedIncome,
            BigDecimal totalApprovedExpense,
            BigDecimal netBalance,
            BigDecimal collectionRatePercent
    ) {}

    public record OutstandingDuesSummary(
            BigDecimal totalOutstandingAmount,
            long pendingBillsCount,
            long pendingUnitsCount,
            BigDecimal currentUserOutstandingAmount,
            long currentUserPendingBillsCount,
            List<MonthlyPendingAggregate> monthlyBreakdown
    ) {}

    public record MonthlyPendingAggregate(
            String month,
            String label,
            long pendingUnitsCount,
            BigDecimal totalPendingAmount
    ) {}

    public record MonthlyComparisonPoint(
            String month,
            String label,
            BigDecimal serviceChargeIncome,
            BigDecimal otherIncome,
            BigDecimal totalIncome,
            BigDecimal totalExpense,
            BigDecimal netBalance
    ) {}

    public record CategoryBreakdownItem(
            String category,
            FinancialEntryType entryType,
            BigDecimal totalAmount,
            BigDecimal percentage
    ) {}
}
