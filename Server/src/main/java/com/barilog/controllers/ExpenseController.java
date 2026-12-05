package com.barilog.controllers;

import com.barilog.dtos.request.BudgetAllocationRequest;
import com.barilog.dtos.request.BudgetCategoryRequest;
import com.barilog.dtos.request.ExpenseRequest;
import com.barilog.dtos.response.BudgetAllocationResponse;
import com.barilog.dtos.response.BudgetCategoryResponse;
import com.barilog.dtos.response.BudgetOverviewResponse;
import com.barilog.dtos.response.ExpenseResponse;
import com.barilog.entities.BudgetPeriodType;
import com.barilog.services.ExpenseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/expenses")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
public class ExpenseController {

    private final ExpenseService expenseService;

    // ------------------------------------------------------------------
    // Categories
    // ------------------------------------------------------------------

    @GetMapping("/categories")
    public ResponseEntity<List<BudgetCategoryResponse>> getCategories(
            @RequestParam Long buildingId,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return ResponseEntity.ok(expenseService.getCategories(buildingId, includeInactive));
    }

    @PostMapping("/categories")
    public ResponseEntity<BudgetCategoryResponse> createCategory(@Valid @RequestBody BudgetCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    public ResponseEntity<BudgetCategoryResponse> updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody BudgetCategoryRequest request) {
        return ResponseEntity.ok(expenseService.updateCategory(id, request));
    }

    @PatchMapping("/categories/{id}/active")
    public ResponseEntity<BudgetCategoryResponse> setCategoryActive(
            @PathVariable Long id,
            @RequestParam boolean value) {
        return ResponseEntity.ok(expenseService.setCategoryActive(id, value));
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long id) {
        expenseService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // Budget Allocations
    // ------------------------------------------------------------------

    @GetMapping("/allocations")
    public ResponseEntity<List<BudgetAllocationResponse>> getAllocations(
            @RequestParam Long buildingId,
            @RequestParam(required = false) BudgetPeriodType period,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return ResponseEntity.ok(expenseService.getAllocations(buildingId, period, year, month));
    }

    @PostMapping("/allocations")
    public ResponseEntity<BudgetAllocationResponse> createAllocation(
            @Valid @RequestBody BudgetAllocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createAllocation(request));
    }

    @PutMapping("/allocations/{id}")
    public ResponseEntity<BudgetAllocationResponse> updateAllocation(
            @PathVariable Long id,
            @Valid @RequestBody BudgetAllocationRequest request) {
        return ResponseEntity.ok(expenseService.updateAllocation(id, request));
    }

    // ------------------------------------------------------------------
    // Expenses
    // ------------------------------------------------------------------

    @GetMapping
    public ResponseEntity<List<ExpenseResponse>> getExpenses(
            @RequestParam Long buildingId,
            @RequestParam(required = false) BudgetPeriodType period,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Long categoryId) {
        return ResponseEntity.ok(expenseService.getExpenses(buildingId, period, year, month, categoryId));
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(@Valid @RequestBody ExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createExpense(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @PathVariable Long id,
            @Valid @RequestBody ExpenseRequest request) {
        return ResponseEntity.ok(expenseService.updateExpense(id, request));
    }

    // ------------------------------------------------------------------
    // Budget Overview & Monitoring
    // ------------------------------------------------------------------

    @GetMapping("/overview")
    public ResponseEntity<BudgetOverviewResponse> getBudgetOverview(
            @RequestParam Long buildingId,
            @RequestParam(defaultValue = "MONTHLY") BudgetPeriodType period,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return ResponseEntity.ok(expenseService.getBudgetOverview(buildingId, period, year, month));
    }
}
