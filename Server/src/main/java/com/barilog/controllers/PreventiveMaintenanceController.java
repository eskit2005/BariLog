package com.barilog.controllers;

import com.barilog.dtos.request.ChecklistResultUpdateRequest;
import com.barilog.dtos.request.PreventiveScheduleRequest;
import com.barilog.dtos.request.WorkOrderAssignRequest;
import com.barilog.dtos.request.WorkOrderSignOffRequest;
import com.barilog.dtos.response.MaintenanceCalendarItemResponse;
import com.barilog.dtos.response.PreventiveScheduleResponse;
import com.barilog.dtos.response.PreventiveWorkOrderResponse;
import com.barilog.entities.WorkOrderStatus;
import com.barilog.services.PreventiveMaintenanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/preventive-maintenance")
@RequiredArgsConstructor
public class PreventiveMaintenanceController {

    private final PreventiveMaintenanceService preventiveMaintenanceService;

    // ------------------------------------------------------------------
    // Schedules (Manager / Admin)
    // ------------------------------------------------------------------

    @GetMapping("/schedules")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<PreventiveScheduleResponse>> getSchedules(
            @RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(preventiveMaintenanceService.getSchedules(buildingId));
    }

    @PostMapping("/schedules")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<PreventiveScheduleResponse> createSchedule(
            @Valid @RequestBody PreventiveScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(preventiveMaintenanceService.createSchedule(request));
    }

    @PutMapping("/schedules/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<PreventiveScheduleResponse> updateSchedule(
            @PathVariable Long id,
            @Valid @RequestBody PreventiveScheduleRequest request) {
        return ResponseEntity.ok(preventiveMaintenanceService.updateSchedule(id, request));
    }

    @PatchMapping("/schedules/{id}/active")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<PreventiveScheduleResponse> setScheduleActive(
            @PathVariable Long id,
            @RequestParam boolean value) {
        return ResponseEntity.ok(preventiveMaintenanceService.setScheduleActive(id, value));
    }

    // ------------------------------------------------------------------
    // On-Demand Due Generation (Manager / Admin)
    // ------------------------------------------------------------------

    @PostMapping("/generate-due")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> generateDueWorkOrders(
            @RequestParam(required = false) Long buildingId,
            @RequestParam(required = false) LocalDate asOfDate) {
        int generated = preventiveMaintenanceService.generateDueWorkOrdersForActor(buildingId, asOfDate);
        return ResponseEntity.ok(Map.of(
                "generatedCount", generated,
                "asOfDate", (asOfDate != null ? asOfDate : LocalDate.now()).toString()
        ));
    }

    // ------------------------------------------------------------------
    // Work Orders, Checklists, and Completion Sign-Off (Manager / Admin / Staff)
    // ------------------------------------------------------------------

    @GetMapping("/work-orders")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<List<PreventiveWorkOrderResponse>> getWorkOrders(
            @RequestParam(required = false) Long buildingId,
            @RequestParam(required = false) WorkOrderStatus status) {
        return ResponseEntity.ok(preventiveMaintenanceService.getWorkOrders(buildingId, status));
    }

    @GetMapping("/work-orders/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<PreventiveWorkOrderResponse> getWorkOrder(@PathVariable Long id) {
        return ResponseEntity.ok(preventiveMaintenanceService.getWorkOrder(id));
    }

    @PatchMapping("/work-orders/{id}/assign")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<PreventiveWorkOrderResponse> assignStaff(
            @PathVariable Long id,
            @RequestBody(required = false) WorkOrderAssignRequest request) {
        return ResponseEntity.ok(preventiveMaintenanceService.assignWorkOrderStaff(id, request));
    }

    @PutMapping("/work-orders/{id}/checklist")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<PreventiveWorkOrderResponse> updateChecklist(
            @PathVariable Long id,
            @Valid @RequestBody ChecklistResultUpdateRequest request) {
        return ResponseEntity.ok(preventiveMaintenanceService.updateChecklistResults(id, request));
    }

    @PostMapping("/work-orders/{id}/complete")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<PreventiveWorkOrderResponse> completeWorkOrder(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) WorkOrderSignOffRequest request) {
        return ResponseEntity.ok(preventiveMaintenanceService.completeWorkOrder(id, request));
    }

    // ------------------------------------------------------------------
    // Maintenance Calendar (Manager / Admin / Staff)
    // ------------------------------------------------------------------

    @GetMapping("/calendar")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<List<MaintenanceCalendarItemResponse>> getCalendar(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(preventiveMaintenanceService.getCalendar(year, month, buildingId));
    }
}
