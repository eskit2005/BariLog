package com.barilog.dtos.response;

import com.barilog.entities.FinancialApprovalStatus;
import com.barilog.entities.FinancialEntryType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record FinancialRecordResponse(
        Long id,
        Long buildingId,
        FinancialEntryType entryType,
        FinancialApprovalStatus approvalStatus,
        String category,
        String title,
        String vendorOrSource,
        BigDecimal amount,
        LocalDate recordMonth,
        LocalDate entryDate,
        String notes,
        String approvedByName,
        Instant createdAt
) {}
