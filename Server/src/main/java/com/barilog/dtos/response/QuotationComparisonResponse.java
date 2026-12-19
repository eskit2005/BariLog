package com.barilog.dtos.response;

import java.math.BigDecimal;
import java.util.List;

public record QuotationComparisonResponse(
        RepairJobResponse repairJob,
        BigDecimal lowestQuotedAmount,
        BigDecimal highestQuotedAmount,
        Long awardedQuotationId,
        List<QuotationResponse> quotations
) {}
