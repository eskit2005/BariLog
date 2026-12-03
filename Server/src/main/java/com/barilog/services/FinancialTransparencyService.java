package com.barilog.services;

import com.barilog.dtos.request.FinancialRecordRequest;
import com.barilog.dtos.request.ReserveFundUpdateRequest;
import com.barilog.dtos.response.FinancialRecordResponse;
import com.barilog.dtos.response.FinancialTransparencyResponse;
import com.barilog.dtos.response.FinancialTransparencyResponse.*;
import com.barilog.dtos.response.ReserveFundResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.BuildingReserveFundRepository;
import com.barilog.repositories.FinancialRecordRepository;
import com.barilog.repositories.ServiceChargeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class FinancialTransparencyService {

    private static final int SCALE = 2;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);
    private static final DateTimeFormatter FULL_MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);

    private final FinancialRecordRepository financialRecordRepository;
    private final BuildingReserveFundRepository reserveFundRepository;
    private final ServiceChargeRepository serviceChargeRepository;
    private final DirectoryAccessService directoryAccess;

    @Transactional(readOnly = true)
    public FinancialTransparencyResponse getDashboard(Long buildingId, String period, String month, Integer year) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireReadAccess(actor, buildingId);

        String normalizedPeriod = (period == null || period.isBlank()) ? "MONTHLY" : period.trim().toUpperCase(Locale.ROOT);
        if (!"MONTHLY".equals(normalizedPeriod) && !"ANNUAL".equals(normalizedPeriod)) {
            throw new IllegalArgumentException("period must be MONTHLY or ANNUAL");
        }

        LocalDate rangeStart;
        LocalDate rangeEnd;
        YearMonth comparisonStart;
        YearMonth comparisonEnd;
        String periodLabel;

        if ("MONTHLY".equals(normalizedPeriod)) {
            YearMonth target = parseYearMonthOrDefault(month);
            rangeStart = target.atDay(1);
            rangeEnd = rangeStart;
            comparisonStart = target.minusMonths(5);
            comparisonEnd = target;
            periodLabel = target.format(FULL_MONTH_FMT);
        } else {
            int targetYear = (year != null) ? year : LocalDate.now().getYear();
            if (targetYear < 2000 || targetYear > 2100) {
                throw new IllegalArgumentException("year must be between 2000 and 2100");
            }
            rangeStart = LocalDate.of(targetYear, 1, 1);
            rangeEnd = LocalDate.of(targetYear, 12, 1);
            comparisonStart = YearMonth.of(targetYear, 1);
            comparisonEnd = YearMonth.of(targetYear, 12);
            periodLabel = String.valueOf(targetYear);
        }

        // Load approved financial records for the selected period & comparison window
        LocalDate windowStart = comparisonStart.atDay(1);
        LocalDate windowEnd = comparisonEnd.atDay(1);
        List<FinancialRecord> windowRecords = financialRecordRepository
                .findByBuildingIdAndApprovalStatusAndRecordMonthBetweenOrderByEntryDateDescIdDesc(
                        buildingId, FinancialApprovalStatus.APPROVED, windowStart, windowEnd);

        List<FinancialRecord> periodRecords = windowRecords.stream()
                .filter(r -> !r.getRecordMonth().isBefore(rangeStart) && !r.getRecordMonth().isAfter(rangeEnd))
                .toList();

        // Load all service charges for the building
        List<ServiceCharge> allCharges = serviceChargeRepository
                .findByApartmentBuildingIdOrderByBillingMonthDescApartmentUnitNumberAsc(buildingId);

        // 1. Summary Metrics for the selected period
        BigDecimal paidServiceCharges = sumCharges(allCharges, rangeStart, rangeEnd, ServiceChargeStatus.PAID);
        BigDecimal pendingServiceCharges = sumCharges(allCharges, rangeStart, rangeEnd, ServiceChargeStatus.PENDING);

        BigDecimal otherIncome = periodRecords.stream()
                .filter(r -> r.getEntryType() == FinancialEntryType.INCOME)
                .map(FinancialRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal totalIncome = paidServiceCharges.add(otherIncome).setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal totalExpense = periodRecords.stream()
                .filter(r -> r.getEntryType() == FinancialEntryType.EXPENSE)
                .map(FinancialRecord::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal netBalance = totalIncome.subtract(totalExpense).setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal totalCollectable = paidServiceCharges.add(pendingServiceCharges);
        BigDecimal collectionRate = totalCollectable.signum() > 0
                ? paidServiceCharges.multiply(HUNDRED).divide(totalCollectable, SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

        SummaryMetrics summary = new SummaryMetrics(
                paidServiceCharges, otherIncome, totalIncome, totalExpense, netBalance, collectionRate
        );

        // 2. Reserve & Sinking Funds
        ReserveFundResponse reserveFunds = reserveFundRepository.findByBuildingId(buildingId)
                .map(f -> toReserveResponse(buildingId, f))
                .orElseGet(() -> new ReserveFundResponse(
                        buildingId,
                        BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                        null,
                        null,
                        null
                ));

        // 3. Aggregate Outstanding Dues (Privacy-Protected: no neighbor names/unit numbers)
        OutstandingDuesSummary outstandingDues = buildOutstandingDues(allCharges, actor);

        // 4. Monthly Comparison Series
        List<MonthlyComparisonPoint> monthlyComparisons = buildMonthlyComparisons(
                comparisonStart, comparisonEnd, allCharges, windowRecords
        );

        // 5. Category Breakdown
        List<CategoryBreakdownItem> categoryBreakdown = buildCategoryBreakdown(
                periodRecords, paidServiceCharges, totalIncome, totalExpense
        );

        // 6. Approved Ledger Records
        List<FinancialRecordResponse> approvedRecordResponses = periodRecords.stream()
                .map(this::toRecordResponse)
                .toList();

        return new FinancialTransparencyResponse(
                building.getId(),
                building.getName(),
                normalizedPeriod,
                periodLabel,
                summary,
                reserveFunds,
                outstandingDues,
                monthlyComparisons,
                categoryBreakdown,
                approvedRecordResponses
        );
    }

    @Transactional
    public FinancialRecordResponse createApprovedRecord(FinancialRecordRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        FinancialRecord record = new FinancialRecord();
        record.setBuilding(building);
        record.setEntryType(request.entryType());
        record.setApprovalStatus(FinancialApprovalStatus.APPROVED);
        record.setCategory(request.category().trim());
        record.setTitle(request.title().trim());
        record.setVendorOrSource(request.vendorOrSource() != null && !request.vendorOrSource().isBlank()
                ? request.vendorOrSource().trim() : null);
        record.setAmount(request.amount().setScale(SCALE, RoundingMode.HALF_UP));
        record.setEntryDate(request.entryDate());
        record.setRecordMonth(request.entryDate().withDayOfMonth(1));
        record.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        record.setApprovedBy(actor);

        return toRecordResponse(financialRecordRepository.save(record));
    }

    @Transactional
    public void deleteRecord(Long recordId) {
        User actor = directoryAccess.currentActor();
        FinancialRecord record = financialRecordRepository.findById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Financial record not found with ID: " + recordId));
        directoryAccess.requireManagementAccess(actor, record.getBuilding().getId());
        financialRecordRepository.delete(record);
    }

    @Transactional
    public ReserveFundResponse updateReserveFunds(ReserveFundUpdateRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());

        BuildingReserveFund fund = reserveFundRepository.findByBuildingId(building.getId())
                .orElseGet(() -> {
                    BuildingReserveFund created = new BuildingReserveFund();
                    created.setBuilding(building);
                    return created;
                });

        fund.setSinkingFundBalance(request.sinkingFundBalance().setScale(SCALE, RoundingMode.HALF_UP));
        fund.setReserveFundBalance(request.reserveFundBalance().setScale(SCALE, RoundingMode.HALF_UP));
        fund.setMonthlySinkingContribution(request.monthlySinkingContribution().setScale(SCALE, RoundingMode.HALF_UP));
        fund.setNotes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null);
        fund.setUpdatedBy(actor);

        return toReserveResponse(building.getId(), reserveFundRepository.save(fund));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private BigDecimal sumCharges(List<ServiceCharge> charges, LocalDate start, LocalDate end, ServiceChargeStatus status) {
        return charges.stream()
                .filter(c -> c.getStatus() == status)
                .filter(c -> !c.getBillingMonth().isBefore(start) && !c.getBillingMonth().isAfter(end))
                .map(ServiceCharge::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, RoundingMode.HALF_UP);
    }

    private OutstandingDuesSummary buildOutstandingDues(List<ServiceCharge> allCharges, User actor) {
        List<ServiceCharge> pending = allCharges.stream()
                .filter(c -> c.getStatus() == ServiceChargeStatus.PENDING)
                .toList();

        BigDecimal totalOutstanding = pending.stream()
                .map(ServiceCharge::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, RoundingMode.HALF_UP);

        long distinctUnits = pending.stream()
                .map(c -> c.getApartment().getId())
                .distinct()
                .count();

        List<ServiceCharge> userPending = pending.stream()
                .filter(c -> c.getApartment().getCurrentResident() != null
                        && Objects.equals(c.getApartment().getCurrentResident().getId(), actor.getId()))
                .toList();

        BigDecimal userOutstanding = userPending.stream()
                .map(ServiceCharge::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, RoundingMode.HALF_UP);

        Map<LocalDate, List<ServiceCharge>> byMonth = new TreeMap<>(Comparator.reverseOrder());
        for (ServiceCharge sc : pending) {
            byMonth.computeIfAbsent(sc.getBillingMonth(), k -> new ArrayList<>()).add(sc);
        }

        List<MonthlyPendingAggregate> monthlyBreakdown = new ArrayList<>();
        for (Map.Entry<LocalDate, List<ServiceCharge>> entry : byMonth.entrySet()) {
            LocalDate m = entry.getKey();
            List<ServiceCharge> items = entry.getValue();
            long unitsCount = items.stream().map(c -> c.getApartment().getId()).distinct().count();
            BigDecimal sum = items.stream()
                    .map(ServiceCharge::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(SCALE, RoundingMode.HALF_UP);
            monthlyBreakdown.add(new MonthlyPendingAggregate(
                    YearMonth.from(m).toString(),
                    m.format(MONTH_LABEL_FMT),
                    unitsCount,
                    sum
            ));
        }

        return new OutstandingDuesSummary(
                totalOutstanding,
                pending.size(),
                distinctUnits,
                userOutstanding,
                userPending.size(),
                monthlyBreakdown
        );
    }

    private List<MonthlyComparisonPoint> buildMonthlyComparisons(
            YearMonth start,
            YearMonth end,
            List<ServiceCharge> allCharges,
            List<FinancialRecord> windowRecords
    ) {
        List<MonthlyComparisonPoint> points = new ArrayList<>();
        YearMonth cursor = start;
        while (!cursor.isAfter(end)) {
            LocalDate monthDate = cursor.atDay(1);

            BigDecimal scIncome = allCharges.stream()
                    .filter(c -> c.getStatus() == ServiceChargeStatus.PAID && monthDate.equals(c.getBillingMonth()))
                    .map(ServiceCharge::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(SCALE, RoundingMode.HALF_UP);

            BigDecimal otherInc = windowRecords.stream()
                    .filter(r -> r.getEntryType() == FinancialEntryType.INCOME && monthDate.equals(r.getRecordMonth()))
                    .map(FinancialRecord::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(SCALE, RoundingMode.HALF_UP);

            BigDecimal exp = windowRecords.stream()
                    .filter(r -> r.getEntryType() == FinancialEntryType.EXPENSE && monthDate.equals(r.getRecordMonth()))
                    .map(FinancialRecord::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(SCALE, RoundingMode.HALF_UP);

            BigDecimal totalInc = scIncome.add(otherInc).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal net = totalInc.subtract(exp).setScale(SCALE, RoundingMode.HALF_UP);

            points.add(new MonthlyComparisonPoint(
                    cursor.toString(),
                    monthDate.format(MONTH_LABEL_FMT),
                    scIncome,
                    otherInc,
                    totalInc,
                    exp,
                    net
            ));
            cursor = cursor.plusMonths(1);
        }
        return points;
    }

    private List<CategoryBreakdownItem> buildCategoryBreakdown(
            List<FinancialRecord> periodRecords,
            BigDecimal paidServiceCharges,
            BigDecimal totalIncome,
            BigDecimal totalExpense
    ) {
        Map<String, BigDecimal> expenseByCategory = new LinkedHashMap<>();
        Map<String, BigDecimal> incomeByCategory = new LinkedHashMap<>();

        if (paidServiceCharges.signum() > 0) {
            incomeByCategory.put("Service Charges", paidServiceCharges);
        }

        for (FinancialRecord r : periodRecords) {
            if (r.getEntryType() == FinancialEntryType.EXPENSE) {
                expenseByCategory.merge(r.getCategory(), r.getAmount(), BigDecimal::add);
            } else {
                incomeByCategory.merge(r.getCategory(), r.getAmount(), BigDecimal::add);
            }
        }

        List<CategoryBreakdownItem> result = new ArrayList<>();
        expenseByCategory.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .forEach(e -> {
                    BigDecimal amt = e.getValue().setScale(SCALE, RoundingMode.HALF_UP);
                    BigDecimal pct = totalExpense.signum() > 0
                            ? amt.multiply(HUNDRED).divide(totalExpense, SCALE, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
                    result.add(new CategoryBreakdownItem(e.getKey(), FinancialEntryType.EXPENSE, amt, pct));
                });

        incomeByCategory.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .forEach(e -> {
                    BigDecimal amt = e.getValue().setScale(SCALE, RoundingMode.HALF_UP);
                    BigDecimal pct = totalIncome.signum() > 0
                            ? amt.multiply(HUNDRED).divide(totalIncome, SCALE, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
                    result.add(new CategoryBreakdownItem(e.getKey(), FinancialEntryType.INCOME, amt, pct));
                });

        return result;
    }

    private YearMonth parseYearMonthOrDefault(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("month must be in YYYY-MM format, e.g. 2026-12");
        }
    }

    private ReserveFundResponse toReserveResponse(Long buildingId, BuildingReserveFund fund) {
        BigDecimal sinking = fund.getSinkingFundBalance().setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal reserve = fund.getReserveFundBalance().setScale(SCALE, RoundingMode.HALF_UP);
        return new ReserveFundResponse(
                buildingId,
                sinking,
                reserve,
                sinking.add(reserve).setScale(SCALE, RoundingMode.HALF_UP),
                fund.getMonthlySinkingContribution().setScale(SCALE, RoundingMode.HALF_UP),
                fund.getNotes(),
                fund.getUpdatedBy() != null ? fund.getUpdatedBy().getName() : null,
                fund.getUpdatedAt()
        );
    }

    private FinancialRecordResponse toRecordResponse(FinancialRecord r) {
        return new FinancialRecordResponse(
                r.getId(),
                r.getBuilding().getId(),
                r.getEntryType(),
                r.getApprovalStatus(),
                r.getCategory(),
                r.getTitle(),
                r.getVendorOrSource(),
                r.getAmount().setScale(SCALE, RoundingMode.HALF_UP),
                r.getRecordMonth(),
                r.getEntryDate(),
                r.getNotes(),
                r.getApprovedBy() != null ? r.getApprovedBy().getName() : null,
                r.getCreatedAt()
        );
    }
}
