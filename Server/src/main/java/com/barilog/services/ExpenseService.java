package com.barilog.services;

import com.barilog.dtos.request.BudgetAllocationRequest;
import com.barilog.dtos.request.BudgetCategoryRequest;
import com.barilog.dtos.request.ExpenseRequest;
import com.barilog.dtos.response.BudgetAllocationResponse;
import com.barilog.dtos.response.BudgetCategoryResponse;
import com.barilog.dtos.response.BudgetOverviewResponse;
import com.barilog.dtos.response.BudgetOverviewResponse.CategoryBudgetSummary;
import com.barilog.dtos.response.BudgetOverviewResponse.MonthlyExpenditureSummary;
import com.barilog.dtos.response.ExpenseResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.ExpenseMapper;
import com.barilog.repositories.BudgetAllocationRepository;
import com.barilog.repositories.BudgetCategoryRepository;
import com.barilog.repositories.ExpenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    private static final int SCALE = 2;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal NEAR_LIMIT_THRESHOLD = new BigDecimal("80.00");
    private static final DateTimeFormatter FULL_MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
    private static final DateTimeFormatter SHORT_MONTH_FMT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);

    private record DefaultCategorySeed(String name, String description) {}

    private static final List<DefaultCategorySeed> DEFAULT_CATEGORIES = List.of(
            new DefaultCategorySeed("Cleaning", "Common area cleaning and sanitation"),
            new DefaultCategorySeed("Security Payroll", "Security staff wages and shift allowances"),
            new DefaultCategorySeed("Generator Fuel", "Diesel and fuel for backup power generators"),
            new DefaultCategorySeed("Elevator Maintenance", "Lift servicing, parts, and safety inspections"),
            new DefaultCategorySeed("General Repairs", "Routine building plumbing, electrical, and civil repairs")
    );

    private final BudgetCategoryRepository categoryRepository;
    private final BudgetAllocationRepository allocationRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseMapper expenseMapper;
    private final DirectoryAccessService directoryAccess;

    // ------------------------------------------------------------------
    // Budget Category Management
    // ------------------------------------------------------------------

    @Transactional
    public List<BudgetCategoryResponse> getCategories(Long buildingId, boolean includeInactive) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, buildingId);
        ensureDefaultCategories(building, actor);

        List<BudgetCategory> list = includeInactive
                ? categoryRepository.findByBuildingIdOrderByIsDefaultDescNameAsc(buildingId)
                : categoryRepository.findByBuildingIdAndIsActiveTrueOrderByIsDefaultDescNameAsc(buildingId);

        return list.stream().map(expenseMapper::toCategoryResponse).toList();
    }

    @Transactional
    public BudgetCategoryResponse createCategory(BudgetCategoryRequest request) {
        if (request.buildingId() == null) {
            throw new IllegalArgumentException("buildingId is required");
        }
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());
        ensureDefaultCategories(building, actor);

        String normalizedName = request.name().trim();
        if (categoryRepository.existsByBuildingIdAndNameIgnoreCase(building.getId(), normalizedName)) {
            throw new DuplicateResourceException("Budget category '" + normalizedName + "' already exists for this building");
        }

        BudgetCategory category = new BudgetCategory();
        category.setBuilding(building);
        category.setName(normalizedName);
        category.setDescription(trimToNull(request.description()));
        category.setIsDefault(false);
        category.setIsActive(true);
        category.setCreatedBy(actor);

        return expenseMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @Transactional
    public BudgetCategoryResponse updateCategory(Long categoryId, BudgetCategoryRequest request) {
        User actor = directoryAccess.currentActor();
        BudgetCategory category = findCategory(categoryId);
        directoryAccess.requireManagementAccess(actor, category.getBuilding().getId());

        if (Boolean.TRUE.equals(category.getIsDefault())) {
            throw new IllegalArgumentException("Default budget categories cannot be renamed or modified");
        }
        if (request.buildingId() != null && !Objects.equals(request.buildingId(), category.getBuilding().getId())) {
            throw new IllegalArgumentException("Cannot move a budget category to another building");
        }

        String normalizedName = request.name().trim();
        if (categoryRepository.existsByBuildingIdAndNameIgnoreCaseAndIdNot(
                category.getBuilding().getId(), normalizedName, categoryId)) {
            throw new DuplicateResourceException("Budget category '" + normalizedName + "' already exists for this building");
        }

        category.setName(normalizedName);
        category.setDescription(trimToNull(request.description()));
        return expenseMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @Transactional
    public BudgetCategoryResponse setCategoryActive(Long categoryId, boolean active) {
        User actor = directoryAccess.currentActor();
        BudgetCategory category = findCategory(categoryId);
        directoryAccess.requireManagementAccess(actor, category.getBuilding().getId());

        if (Boolean.TRUE.equals(category.getIsDefault()) && !active) {
            throw new IllegalArgumentException("Default budget categories cannot be deactivated");
        }

        category.setIsActive(active);
        return expenseMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @Transactional
    public void deleteCategory(Long categoryId) {
        User actor = directoryAccess.currentActor();
        BudgetCategory category = findCategory(categoryId);
        directoryAccess.requireManagementAccess(actor, category.getBuilding().getId());

        if (Boolean.TRUE.equals(category.getIsDefault())) {
            throw new IllegalArgumentException("Default budget categories cannot be deleted");
        }
        if (allocationRepository.existsByCategoryId(categoryId) || expenseRepository.existsByCategoryId(categoryId)) {
            throw new DuplicateResourceException(
                    "Cannot delete category '" + category.getName()
                            + "' because it has existing budget allocations or expenses. Deactivate it instead.");
        }
        categoryRepository.delete(category);
    }

    // ------------------------------------------------------------------
    // Budget Allocation Management
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BudgetAllocationResponse> getAllocations(
            Long buildingId,
            BudgetPeriodType period,
            Integer year,
            Integer month) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        List<BudgetAllocation> list;
        if (period == BudgetPeriodType.MONTHLY) {
            int targetYear = validateYearOrDefault(year);
            if (month != null) {
                validateMonth(month);
                list = allocationRepository
                        .findByBuildingIdAndPeriodTypeAndBudgetYearAndBudgetMonthOrderByCategoryNameAsc(
                                buildingId, BudgetPeriodType.MONTHLY, targetYear, month);
            } else {
                list = allocationRepository
                        .findByBuildingIdAndPeriodTypeAndBudgetYearOrderByBudgetMonthAscCategoryNameAsc(
                                buildingId, BudgetPeriodType.MONTHLY, targetYear);
            }
        } else if (period == BudgetPeriodType.ANNUAL) {
            int targetYear = validateYearOrDefault(year);
            list = allocationRepository
                    .findByBuildingIdAndPeriodTypeAndBudgetYearOrderByBudgetMonthAscCategoryNameAsc(
                            buildingId, BudgetPeriodType.ANNUAL, targetYear);
        } else {
            list = allocationRepository.findByBuildingIdOrderByBudgetYearDescBudgetMonthDescCategoryNameAsc(buildingId);
        }

        return list.stream().map(expenseMapper::toAllocationResponse).toList();
    }

    @Transactional
    public BudgetAllocationResponse createAllocation(BudgetAllocationRequest request) {
        if (request.buildingId() == null) {
            throw new IllegalArgumentException("buildingId is required");
        }
        if (request.categoryId() == null) {
            throw new IllegalArgumentException("categoryId is required");
        }
        if (request.periodType() == null) {
            throw new IllegalArgumentException("periodType is required (MONTHLY or ANNUAL)");
        }
        if (request.budgetYear() == null) {
            throw new IllegalArgumentException("budgetYear is required");
        }

        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());
        validatePeriodFields(request.periodType(), request.budgetYear(), request.budgetMonth());

        BudgetCategory category = resolveCategoryForBuilding(actor, building.getId(), request.categoryId());
        if (!Boolean.TRUE.equals(category.getIsActive())) {
            throw new IllegalArgumentException("Cannot create a budget allocation for an inactive category");
        }

        boolean duplicate = request.periodType() == BudgetPeriodType.MONTHLY
                ? allocationRepository.existsByBuildingIdAndCategoryIdAndPeriodTypeAndBudgetYearAndBudgetMonth(
                        building.getId(), category.getId(), BudgetPeriodType.MONTHLY,
                        request.budgetYear(), request.budgetMonth())
                : allocationRepository.existsByBuildingIdAndCategoryIdAndPeriodTypeAndBudgetYearAndBudgetMonthIsNull(
                        building.getId(), category.getId(), BudgetPeriodType.ANNUAL, request.budgetYear());

        if (duplicate) {
            throw new DuplicateResourceException(
                    "A budget allocation already exists for this building, category, and budget period");
        }

        BudgetAllocation allocation = new BudgetAllocation();
        allocation.setBuilding(building);
        allocation.setCategory(category);
        allocation.setPeriodType(request.periodType());
        allocation.setBudgetYear(request.budgetYear());
        allocation.setBudgetMonth(request.periodType() == BudgetPeriodType.MONTHLY ? request.budgetMonth() : null);
        allocation.setAllocatedAmount(scaleAmount(request.allocatedAmount()));
        allocation.setNotes(trimToNull(request.notes()));
        allocation.setCreatedBy(actor);
        allocation.setUpdatedBy(actor);

        return expenseMapper.toAllocationResponse(allocationRepository.save(allocation));
    }

    @Transactional
    public BudgetAllocationResponse updateAllocation(Long allocationId, BudgetAllocationRequest request) {
        User actor = directoryAccess.currentActor();
        BudgetAllocation allocation = allocationRepository.findById(allocationId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget allocation not found with ID: " + allocationId));
        directoryAccess.requireManagementAccess(actor, allocation.getBuilding().getId());

        if (request.buildingId() != null && !Objects.equals(request.buildingId(), allocation.getBuilding().getId())) {
            throw new IllegalArgumentException("Cannot change building on an existing budget allocation");
        }
        if (request.categoryId() != null && !Objects.equals(request.categoryId(), allocation.getCategory().getId())) {
            throw new IllegalArgumentException("Cannot change category on an existing budget allocation");
        }
        if (request.periodType() != null && request.periodType() != allocation.getPeriodType()) {
            throw new IllegalArgumentException("Cannot change periodType on an existing budget allocation");
        }
        if (request.budgetYear() != null && !Objects.equals(request.budgetYear(), allocation.getBudgetYear())) {
            throw new IllegalArgumentException("Cannot change budgetYear on an existing budget allocation");
        }
        if (request.budgetMonth() != null && !Objects.equals(request.budgetMonth(), allocation.getBudgetMonth())) {
            throw new IllegalArgumentException("Cannot change budgetMonth on an existing budget allocation");
        }

        allocation.setAllocatedAmount(scaleAmount(request.allocatedAmount()));
        allocation.setNotes(trimToNull(request.notes()));
        allocation.setUpdatedBy(actor);

        return expenseMapper.toAllocationResponse(allocationRepository.save(allocation));
    }

    // ------------------------------------------------------------------
    // Expense Recording & Editing
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ExpenseResponse> getExpenses(
            Long buildingId,
            BudgetPeriodType period,
            Integer year,
            Integer month,
            Long categoryId) {
        User actor = directoryAccess.currentActor();
        directoryAccess.requireManagementAccess(actor, buildingId);

        List<Expense> expenses;
        if (period != null) {
            DateWindow window = resolveDateWindow(period, year, month);
            if (categoryId != null) {
                resolveCategoryForBuilding(actor, buildingId, categoryId);
                expenses = expenseRepository
                        .findByBuildingIdAndCategoryIdAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
                                buildingId, categoryId, window.start(), window.end());
            } else {
                expenses = expenseRepository
                        .findByBuildingIdAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
                                buildingId, window.start(), window.end());
            }
        } else {
            expenses = expenseRepository.findByBuildingIdOrderByExpenseDateDescIdDesc(buildingId);
            if (categoryId != null) {
                resolveCategoryForBuilding(actor, buildingId, categoryId);
                expenses = expenses.stream()
                        .filter(e -> Objects.equals(e.getCategory().getId(), categoryId))
                        .toList();
            }
        }

        return expenses.stream().map(expenseMapper::toExpenseResponse).toList();
    }

    @Transactional
    public ExpenseResponse createExpense(ExpenseRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());
        BudgetCategory category = resolveCategoryForBuilding(actor, building.getId(), request.categoryId());

        if (!Boolean.TRUE.equals(category.getIsActive())) {
            throw new IllegalArgumentException("Cannot record a new expense under an inactive category");
        }

        Expense expense = new Expense();
        expense.setBuilding(building);
        expense.setCategory(category);
        applyExpenseFields(expense, request);
        expense.setCreatedBy(actor);
        expense.setUpdatedBy(actor);

        return expenseMapper.toExpenseResponse(expenseRepository.save(expense));
    }

    @Transactional
    public ExpenseResponse updateExpense(Long expenseId, ExpenseRequest request) {
        User actor = directoryAccess.currentActor();
        Expense expense = expenseRepository.findById(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found with ID: " + expenseId));
        Long buildingId = expense.getBuilding().getId();
        directoryAccess.requireManagementAccess(actor, buildingId);

        if (request.buildingId() != null && !Objects.equals(request.buildingId(), buildingId)) {
            throw new IllegalArgumentException("Cannot move an expense to another building");
        }

        BudgetCategory targetCategory = resolveCategoryForBuilding(actor, buildingId, request.categoryId());
        boolean retainingSameCategory = Objects.equals(targetCategory.getId(), expense.getCategory().getId());
        if (!retainingSameCategory && !Boolean.TRUE.equals(targetCategory.getIsActive())) {
            throw new IllegalArgumentException("Cannot change an expense to an inactive category");
        }

        expense.setCategory(targetCategory);
        applyExpenseFields(expense, request);
        expense.setUpdatedBy(actor);

        return expenseMapper.toExpenseResponse(expenseRepository.save(expense));
    }

    // ------------------------------------------------------------------
    // Expense Monitoring & Budget Overview
    // ------------------------------------------------------------------

    @Transactional
    public BudgetOverviewResponse getBudgetOverview(
            Long buildingId,
            BudgetPeriodType period,
            Integer year,
            Integer month) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, buildingId);
        ensureDefaultCategories(building, actor);

        BudgetPeriodType effectivePeriod = period != null ? period : BudgetPeriodType.MONTHLY;
        DateWindow window = resolveDateWindow(effectivePeriod, year, month);

        List<BudgetAllocation> allocations = effectivePeriod == BudgetPeriodType.MONTHLY
                ? allocationRepository.findByBuildingIdAndPeriodTypeAndBudgetYearAndBudgetMonthOrderByCategoryNameAsc(
                        buildingId, BudgetPeriodType.MONTHLY, window.year(), window.month())
                : allocationRepository.findByBuildingIdAndPeriodTypeAndBudgetYearOrderByBudgetMonthAscCategoryNameAsc(
                        buildingId, BudgetPeriodType.ANNUAL, window.year());

        List<Expense> periodExpenses = expenseRepository
                .findByBuildingIdAndExpenseDateBetweenOrderByExpenseDateDescIdDesc(
                        buildingId, window.start(), window.end());

        Map<Long, BudgetAllocation> allocationByCategoryId = new LinkedHashMap<>();
        for (BudgetAllocation alloc : allocations) {
            allocationByCategoryId.put(alloc.getCategory().getId(), alloc);
        }

        Map<Long, BigDecimal> spentByCategoryId = new LinkedHashMap<>();
        Map<Long, BudgetCategory> categoryById = new LinkedHashMap<>();
        for (BudgetAllocation alloc : allocations) {
            categoryById.put(alloc.getCategory().getId(), alloc.getCategory());
        }
        for (Expense exp : periodExpenses) {
            Long catId = exp.getCategory().getId();
            categoryById.putIfAbsent(catId, exp.getCategory());
            spentByCategoryId.merge(catId, exp.getAmount(), BigDecimal::add);
        }

        List<BudgetCategory> sortedCategories = categoryById.values().stream()
                .sorted(Comparator.comparing((BudgetCategory c) -> !Boolean.TRUE.equals(c.getIsDefault()))
                        .thenComparing(BudgetCategory::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<CategoryBudgetSummary> categorySummaries = new ArrayList<>();
        BigDecimal totalAllocated = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal totalActual = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal totalAllocatedOverspending = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        int overBudgetCount = 0;
        int missingAllocationCount = 0;

        for (BudgetCategory cat : sortedCategories) {
            BudgetAllocation alloc = allocationByCategoryId.get(cat.getId());
            boolean hasAllocation = alloc != null;
            BigDecimal actual = spentByCategoryId.getOrDefault(cat.getId(), BigDecimal.ZERO)
                    .setScale(SCALE, RoundingMode.HALF_UP);
            totalActual = totalActual.add(actual).setScale(SCALE, RoundingMode.HALF_UP);

            if (!hasAllocation) {
                missingAllocationCount++;
                String warningType = effectivePeriod == BudgetPeriodType.MONTHLY
                        ? "NO_MONTHLY_ALLOCATION"
                        : "NO_ANNUAL_ALLOCATION";
                String warningMessage = effectivePeriod == BudgetPeriodType.MONTHLY
                        ? "No monthly allocation"
                        : "No annual allocation";

                categorySummaries.add(new CategoryBudgetSummary(
                        cat.getId(),
                        cat.getName(),
                        cat.getIsActive(),
                        cat.getIsDefault(),
                        false,
                        null,
                        actual,
                        null,
                        null,
                        false,
                        BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                        warningType,
                        warningMessage
                ));
                continue;
            }

            BigDecimal allocated = alloc.getAllocatedAmount().setScale(SCALE, RoundingMode.HALF_UP);
            totalAllocated = totalAllocated.add(allocated).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal remaining = allocated.subtract(actual).setScale(SCALE, RoundingMode.HALF_UP);

            if (allocated.signum() == 0) {
                if (actual.signum() > 0) {
                    overBudgetCount++;
                    totalAllocatedOverspending = totalAllocatedOverspending.add(actual).setScale(SCALE, RoundingMode.HALF_UP);
                    categorySummaries.add(new CategoryBudgetSummary(
                            cat.getId(),
                            cat.getName(),
                            cat.getIsActive(),
                            cat.getIsDefault(),
                            true,
                            allocated,
                            actual,
                            remaining,
                            null,
                            true,
                            actual,
                            "OVER_BUDGET",
                            "Overspent by " + actual.toPlainString()
                    ));
                } else {
                    categorySummaries.add(new CategoryBudgetSummary(
                            cat.getId(),
                            cat.getName(),
                            cat.getIsActive(),
                            cat.getIsDefault(),
                            true,
                            allocated,
                            actual,
                            remaining,
                            null,
                            false,
                            BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                            "WITHIN_BUDGET",
                            "Within budget"
                    ));
                }
            } else {
                BigDecimal utilization = actual.multiply(HUNDRED).divide(allocated, SCALE, RoundingMode.HALF_UP);
                if (actual.compareTo(allocated) > 0) {
                    BigDecimal overspent = actual.subtract(allocated).setScale(SCALE, RoundingMode.HALF_UP);
                    overBudgetCount++;
                    totalAllocatedOverspending = totalAllocatedOverspending.add(overspent).setScale(SCALE, RoundingMode.HALF_UP);
                    categorySummaries.add(new CategoryBudgetSummary(
                            cat.getId(),
                            cat.getName(),
                            cat.getIsActive(),
                            cat.getIsDefault(),
                            true,
                            allocated,
                            actual,
                            remaining,
                            utilization,
                            true,
                            overspent,
                            "OVER_BUDGET",
                            "Overspent by " + overspent.toPlainString()
                    ));
                } else {
                    boolean nearLimit = utilization.compareTo(NEAR_LIMIT_THRESHOLD) >= 0;
                    categorySummaries.add(new CategoryBudgetSummary(
                            cat.getId(),
                            cat.getName(),
                            cat.getIsActive(),
                            cat.getIsDefault(),
                            true,
                            allocated,
                            actual,
                            remaining,
                            utilization,
                            false,
                            BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP),
                            nearLimit ? "NEAR_LIMIT" : "WITHIN_BUDGET",
                            nearLimit ? "Nearing budget limit" : "Within budget"
                    ));
                }
            }
        }

        BigDecimal totalRemaining = totalAllocated.subtract(totalActual).setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal overallUtilization = totalAllocated.signum() > 0
                ? totalActual.multiply(HUNDRED).divide(totalAllocated, SCALE, RoundingMode.HALF_UP)
                : null;
        boolean hasWarnings = overBudgetCount > 0 || missingAllocationCount > 0;

        List<MonthlyExpenditureSummary> monthlySummaries = buildMonthlySummaries(
                effectivePeriod, window.year(), window.month(), periodExpenses);

        return new BudgetOverviewResponse(
                building.getId(),
                building.getName(),
                effectivePeriod,
                window.label(),
                window.year(),
                window.month(),
                totalAllocated,
                totalActual,
                totalRemaining,
                overallUtilization,
                totalAllocatedOverspending,
                overBudgetCount,
                missingAllocationCount,
                hasWarnings,
                categorySummaries,
                monthlySummaries
        );
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void ensureDefaultCategories(Building building, User actor) {
        List<BudgetCategory> existing = categoryRepository.findByBuildingIdOrderByIsDefaultDescNameAsc(building.getId());
        Set<String> existingNames = new HashSet<>();
        for (BudgetCategory cat : existing) {
            existingNames.add(cat.getName().trim().toLowerCase(Locale.ROOT));
        }

        List<BudgetCategory> toCreate = new ArrayList<>();
        for (DefaultCategorySeed seed : DEFAULT_CATEGORIES) {
            if (!existingNames.contains(seed.name().toLowerCase(Locale.ROOT))) {
                BudgetCategory cat = new BudgetCategory();
                cat.setBuilding(building);
                cat.setName(seed.name());
                cat.setDescription(seed.description());
                cat.setIsDefault(true);
                cat.setIsActive(true);
                cat.setCreatedBy(actor);
                toCreate.add(cat);
            }
        }
        if (!toCreate.isEmpty()) {
            categoryRepository.saveAll(toCreate);
        }
    }

    private BudgetCategory findCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget category not found with ID: " + categoryId));
    }

    private BudgetCategory resolveCategoryForBuilding(User actor, Long buildingId, Long categoryId) {
        BudgetCategory category = findCategory(categoryId);
        directoryAccess.requireManagementAccess(actor, category.getBuilding().getId());
        if (!Objects.equals(category.getBuilding().getId(), buildingId)) {
            throw new IllegalArgumentException("Budget category does not belong to the selected building");
        }
        return category;
    }

    private void applyExpenseFields(Expense expense, ExpenseRequest request) {
        expense.setExpenseDate(request.expenseDate());
        expense.setDescription(request.description().trim());
        expense.setAmount(scaleAmount(request.amount()));
        expense.setVendorName(trimToNull(request.vendorName()));
        expense.setVendorContact(trimToNull(request.vendorContact()));
        expense.setVoucherNumber(trimToNull(request.voucherNumber()));
        expense.setVoucherDate(request.voucherDate());
        expense.setNotes(trimToNull(request.notes()));
    }

    private BigDecimal scaleAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Amount is required");
        }
        return amount.setScale(SCALE, RoundingMode.HALF_UP);
    }

    private void validatePeriodFields(BudgetPeriodType periodType, Integer year, Integer month) {
        validateYear(year);
        if (periodType == BudgetPeriodType.MONTHLY) {
            if (month == null) {
                throw new IllegalArgumentException("budgetMonth (1-12) is required for MONTHLY allocations");
            }
            validateMonth(month);
        } else if (month != null) {
            throw new IllegalArgumentException("budgetMonth must be omitted for ANNUAL allocations");
        }
    }

    private int validateYearOrDefault(Integer year) {
        int resolved = year != null ? year : LocalDate.now().getYear();
        validateYear(resolved);
        return resolved;
    }

    private void validateYear(Integer year) {
        if (year == null || year < 2000 || year > 2100) {
            throw new IllegalArgumentException("year must be between 2000 and 2100");
        }
    }

    private void validateMonth(Integer month) {
        if (month == null || month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be between 1 and 12");
        }
    }

    private record DateWindow(int year, Integer month, LocalDate start, LocalDate end, String label) {}

    private DateWindow resolveDateWindow(BudgetPeriodType period, Integer year, Integer month) {
        int targetYear = validateYearOrDefault(year);
        if (period == BudgetPeriodType.MONTHLY) {
            int targetMonth = month != null ? month : LocalDate.now().getMonthValue();
            validateMonth(targetMonth);
            YearMonth ym = YearMonth.of(targetYear, targetMonth);
            return new DateWindow(targetYear, targetMonth, ym.atDay(1), ym.atEndOfMonth(), ym.format(FULL_MONTH_FMT));
        }
        return new DateWindow(
                targetYear,
                null,
                LocalDate.of(targetYear, 1, 1),
                LocalDate.of(targetYear, 12, 31),
                String.valueOf(targetYear)
        );
    }

    private List<MonthlyExpenditureSummary> buildMonthlySummaries(
            BudgetPeriodType period,
            int year,
            Integer month,
            List<Expense> expenses) {
        Map<Integer, BigDecimal> sums = new HashMap<>();
        Map<Integer, Long> counts = new HashMap<>();
        for (Expense exp : expenses) {
            int m = exp.getExpenseDate().getMonthValue();
            sums.merge(m, exp.getAmount(), BigDecimal::add);
            counts.merge(m, 1L, Long::sum);
        }

        int startMonth = (period == BudgetPeriodType.MONTHLY && month != null) ? month : 1;
        int endMonth = (period == BudgetPeriodType.MONTHLY && month != null) ? month : 12;

        List<MonthlyExpenditureSummary> summaries = new ArrayList<>();
        for (int m = startMonth; m <= endMonth; m++) {
            YearMonth ym = YearMonth.of(year, m);
            summaries.add(new MonthlyExpenditureSummary(
                    m,
                    ym.toString(),
                    ym.format(SHORT_MONTH_FMT),
                    sums.getOrDefault(m, BigDecimal.ZERO).setScale(SCALE, RoundingMode.HALF_UP),
                    counts.getOrDefault(m, 0L)
            ));
        }
        return summaries;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
