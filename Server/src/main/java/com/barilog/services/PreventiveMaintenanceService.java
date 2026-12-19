package com.barilog.services;

import com.barilog.dtos.request.ChecklistResultUpdateRequest;
import com.barilog.dtos.request.PreventiveScheduleRequest;
import com.barilog.dtos.request.WorkOrderAssignRequest;
import com.barilog.dtos.request.WorkOrderSignOffRequest;
import com.barilog.dtos.response.MaintenanceCalendarItemResponse;
import com.barilog.dtos.response.PreventiveScheduleResponse;
import com.barilog.dtos.response.PreventiveScheduleResponse.ChecklistItemResponse;
import com.barilog.dtos.response.PreventiveWorkOrderResponse;
import com.barilog.dtos.response.PreventiveWorkOrderResponse.ChecklistResultResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.PreventiveScheduleRepository;
import com.barilog.repositories.PreventiveWorkOrderRepository;
import com.barilog.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PreventiveMaintenanceService {

    private static final int MAX_OCCURRENCES_PER_RUN = 200;

    private final PreventiveScheduleRepository scheduleRepository;
    private final PreventiveWorkOrderRepository workOrderRepository;
    private final UserRepository userRepository;
    private final DirectoryAccessService directoryAccess;

    // ------------------------------------------------------------------
    // Preventive Schedules (Manager / Admin)
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PreventiveScheduleResponse> getSchedules(Long buildingId) {
        User actor = directoryAccess.currentActor();
        List<PreventiveSchedule> list;
        if (buildingId != null) {
            directoryAccess.requireManagementAccess(actor, buildingId);
            list = scheduleRepository.findByBuildingIdOrderByIsActiveDescNextDueDateAscIdDesc(buildingId);
        } else {
            List<Long> buildingIds = managedBuildingIds(actor);
            if (buildingIds.isEmpty()) {
                return List.of();
            }
            list = scheduleRepository.findByBuildingIdInOrderByIsActiveDescNextDueDateAscIdDesc(buildingIds);
        }
        return list.stream().map(this::toScheduleResponse).toList();
    }

    @Transactional
    public PreventiveScheduleResponse createSchedule(PreventiveScheduleRequest request) {
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.buildingId());
        validateStartDate(request.startDate());
        User staff = resolveActiveStaff(request.assignedStaffId());

        PreventiveSchedule schedule = new PreventiveSchedule();
        schedule.setBuilding(building);
        schedule.setTitle(request.title().trim());
        schedule.setEquipmentName(request.equipmentName().trim());
        schedule.setDescription(trimToNull(request.description()));
        schedule.setRecurrencePattern(request.recurrencePattern());
        schedule.setStartDate(request.startDate());
        schedule.setNextDueDate(request.startDate());
        schedule.setIsActive(true);
        schedule.setAssignedStaff(staff);
        schedule.setCreatedBy(actor);
        schedule.setUpdatedBy(actor);

        InspectionChecklist checklist = new InspectionChecklist();
        checklist.setSchedule(schedule);
        applyChecklistFields(checklist, request);
        schedule.setChecklist(checklist);

        return toScheduleResponse(scheduleRepository.save(schedule));
    }

    @Transactional
    public PreventiveScheduleResponse updateSchedule(Long scheduleId, PreventiveScheduleRequest request) {
        User actor = directoryAccess.currentActor();
        PreventiveSchedule schedule = findSchedule(scheduleId);
        directoryAccess.requireManagementAccess(actor, schedule.getBuilding().getId());

        if (!Objects.equals(request.buildingId(), schedule.getBuilding().getId())) {
            throw new IllegalArgumentException("Cannot move a preventive schedule to another building");
        }
        validateStartDate(request.startDate());
        User staff = resolveActiveStaff(request.assignedStaffId());

        schedule.setTitle(request.title().trim());
        schedule.setEquipmentName(request.equipmentName().trim());
        schedule.setDescription(trimToNull(request.description()));
        schedule.setRecurrencePattern(request.recurrencePattern());
        schedule.setStartDate(request.startDate());
        if (schedule.getNextDueDate().isBefore(request.startDate())) {
            schedule.setNextDueDate(request.startDate());
        }
        schedule.setAssignedStaff(staff);
        schedule.setUpdatedBy(actor);

        InspectionChecklist checklist = schedule.getChecklist();
        if (checklist == null) {
            checklist = new InspectionChecklist();
            checklist.setSchedule(schedule);
            schedule.setChecklist(checklist);
        }
        applyChecklistFields(checklist, request);

        return toScheduleResponse(scheduleRepository.save(schedule));
    }

    @Transactional
    public PreventiveScheduleResponse setScheduleActive(Long scheduleId, boolean active) {
        User actor = directoryAccess.currentActor();
        PreventiveSchedule schedule = findSchedule(scheduleId);
        directoryAccess.requireManagementAccess(actor, schedule.getBuilding().getId());

        schedule.setIsActive(active);
        schedule.setUpdatedBy(actor);
        return toScheduleResponse(scheduleRepository.save(schedule));
    }

    // ------------------------------------------------------------------
    // Automatic & On-Demand Work Order Generation
    // ------------------------------------------------------------------

    /**
     * Generates work orders for all active schedules across all buildings due on or before {@code asOfDate}.
     * Used by the background scheduler job.
     */
    @Transactional
    public int generateDueWorkOrders(LocalDate asOfDate) {
        LocalDate targetDate = asOfDate != null ? asOfDate : LocalDate.now();
        List<PreventiveSchedule> dueSchedules = scheduleRepository
                .findByIsActiveTrueAndNextDueDateLessThanEqualOrderByNextDueDateAscIdAsc(targetDate);
        return generateForSchedules(dueSchedules, targetDate);
    }

    /**
     * Generates due work orders scoped to buildings managed by the authenticated Manager/Admin.
     */
    @Transactional
    public int generateDueWorkOrdersForActor(Long buildingId, LocalDate asOfDate) {
        User actor = directoryAccess.currentActor();
        LocalDate targetDate = asOfDate != null ? asOfDate : LocalDate.now();

        List<PreventiveSchedule> candidates;
        if (buildingId != null) {
            directoryAccess.requireManagementAccess(actor, buildingId);
            candidates = scheduleRepository.findByBuildingIdAndIsActiveTrueOrderByNextDueDateAscIdAsc(buildingId);
        } else {
            List<Long> buildingIds = managedBuildingIds(actor);
            if (buildingIds.isEmpty()) {
                return 0;
            }
            candidates = scheduleRepository.findByBuildingIdInOrderByIsActiveDescNextDueDateAscIdDesc(buildingIds)
                    .stream()
                    .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                    .toList();
        }

        List<PreventiveSchedule> dueSchedules = candidates.stream()
                .filter(s -> !s.getNextDueDate().isAfter(targetDate))
                .toList();
        return generateForSchedules(dueSchedules, targetDate);
    }

    private int generateForSchedules(List<PreventiveSchedule> dueSchedules, LocalDate targetDate) {
        int createdCount = 0;
        for (PreventiveSchedule schedule : dueSchedules) {
            if (!Boolean.TRUE.equals(schedule.getIsActive())) {
                continue;
            }
            LocalDate due = schedule.getNextDueDate();
            int iterations = 0;
            while (!due.isAfter(targetDate) && iterations < MAX_OCCURRENCES_PER_RUN) {
                iterations++;
                if (!workOrderRepository.existsByScheduleIdAndScheduledDate(schedule.getId(), due)) {
                    PreventiveWorkOrder wo = buildWorkOrder(schedule, due);
                    workOrderRepository.saveAndFlush(wo);
                    createdCount++;
                }
                due = schedule.getRecurrencePattern().nextDate(due);
            }
            if (!due.equals(schedule.getNextDueDate())) {
                schedule.setNextDueDate(due);
                scheduleRepository.save(schedule);
            }
        }
        return createdCount;
    }

    private PreventiveWorkOrder buildWorkOrder(PreventiveSchedule schedule, LocalDate scheduledDate) {
        PreventiveWorkOrder wo = new PreventiveWorkOrder();
        wo.setSchedule(schedule);
        wo.setBuilding(schedule.getBuilding());
        wo.setTitleSnapshot(schedule.getTitle());
        wo.setEquipmentSnapshot(schedule.getEquipmentName());
        wo.setInstructionsSnapshot(schedule.getDescription());
        wo.setScheduledDate(scheduledDate);
        wo.setStatus(WorkOrderStatus.PENDING);
        wo.setAssignedStaff(schedule.getAssignedStaff());

        InspectionChecklist checklist = schedule.getChecklist();
        if (checklist != null && checklist.getItems() != null) {
            List<WorkOrderChecklistResult> results = new ArrayList<>();
            for (InspectionChecklistItem item : checklist.getItems()) {
                WorkOrderChecklistResult res = new WorkOrderChecklistResult();
                res.setWorkOrder(wo);
                res.setChecklistItem(item);
                res.setSortOrder(item.getSortOrder());
                res.setItemLabelSnapshot(item.getItemLabel());
                res.setIsRequired(item.getIsRequired());
                res.setResultStatus(ChecklistItemResultStatus.PENDING);
                results.add(res);
            }
            wo.setChecklistResults(results);
        }
        return wo;
    }

    // ------------------------------------------------------------------
    // Work Orders, Checklists, and Completion Sign-off
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PreventiveWorkOrderResponse> getWorkOrders(Long buildingId, WorkOrderStatus status) {
        User actor = directoryAccess.currentActor();
        List<PreventiveWorkOrder> list;

        if ("STAFF".equals(actor.getRole())) {
            list = (buildingId != null)
                    ? workOrderRepository.findByBuildingIdAndAssignedStaffIdOrderByScheduledDateDescIdDesc(buildingId, actor.getId())
                    : workOrderRepository.findByAssignedStaffIdOrderByScheduledDateDescIdDesc(actor.getId());
        } else if (isManagement(actor)) {
            if (buildingId != null) {
                directoryAccess.requireManagementAccess(actor, buildingId);
                list = workOrderRepository.findByBuildingIdOrderByScheduledDateDescIdDesc(buildingId);
            } else {
                List<Long> buildingIds = managedBuildingIds(actor);
                list = buildingIds.isEmpty()
                        ? List.of()
                        : workOrderRepository.findByBuildingIdInOrderByScheduledDateDescIdDesc(buildingIds);
            }
        } else {
            throw new AccessDeniedException("Preventive maintenance work orders are restricted to managers and staff");
        }

        LocalDate today = LocalDate.now();
        return list.stream()
                .filter(wo -> status == null || wo.getStatus() == status)
                .map(wo -> toWorkOrderResponse(wo, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public PreventiveWorkOrderResponse getWorkOrder(Long workOrderId) {
        User actor = directoryAccess.currentActor();
        PreventiveWorkOrder wo = findWorkOrder(workOrderId);
        requireWorkOrderAccess(actor, wo);
        return toWorkOrderResponse(wo, LocalDate.now());
    }

    @Transactional
    public PreventiveWorkOrderResponse assignWorkOrderStaff(Long workOrderId, WorkOrderAssignRequest request) {
        User actor = directoryAccess.currentActor();
        PreventiveWorkOrder wo = findWorkOrder(workOrderId);
        directoryAccess.requireManagementAccess(actor, wo.getBuilding().getId());

        if (wo.getStatus() == WorkOrderStatus.COMPLETED) {
            throw new IllegalArgumentException("Cannot reassign a completed work order");
        }
        User staff = resolveActiveStaff(request != null ? request.assignedStaffId() : null);
        wo.setAssignedStaff(staff);
        return toWorkOrderResponse(workOrderRepository.save(wo), LocalDate.now());
    }

    @Transactional
    public PreventiveWorkOrderResponse updateChecklistResults(Long workOrderId, ChecklistResultUpdateRequest request) {
        User actor = directoryAccess.currentActor();
        PreventiveWorkOrder wo = findWorkOrder(workOrderId);
        requireWorkOrderAccess(actor, wo);

        if (wo.getStatus() == WorkOrderStatus.COMPLETED) {
            throw new IllegalArgumentException("Completed work orders cannot be modified");
        }

        applyChecklistResults(wo, request.results());
        if (wo.getStatus() == WorkOrderStatus.PENDING) {
            wo.setStatus(WorkOrderStatus.IN_PROGRESS);
        }
        return toWorkOrderResponse(workOrderRepository.save(wo), LocalDate.now());
    }

    @Transactional
    public PreventiveWorkOrderResponse completeWorkOrder(Long workOrderId, WorkOrderSignOffRequest request) {
        User actor = directoryAccess.currentActor();
        PreventiveWorkOrder wo = findWorkOrder(workOrderId);
        requireWorkOrderAccess(actor, wo);

        if (wo.getStatus() == WorkOrderStatus.COMPLETED) {
            throw new IllegalArgumentException("Work order is already completed");
        }

        if (request != null && request.results() != null && !request.results().isEmpty()) {
            applyChecklistResults(wo, request.results());
        }

        boolean missingRequired = wo.getChecklistResults().stream()
                .filter(r -> Boolean.TRUE.equals(r.getIsRequired()))
                .anyMatch(r -> r.getResultStatus() == ChecklistItemResultStatus.PENDING);
        if (missingRequired) {
            throw new IllegalArgumentException(
                    "All required inspection checklist items must be recorded before signing off");
        }

        wo.setStatus(WorkOrderStatus.COMPLETED);
        wo.setCompletedBy(actor);
        wo.setCompletedAt(Instant.now());
        wo.setCompletionNotes(trimToNull(request != null ? request.completionNotes() : null));

        return toWorkOrderResponse(workOrderRepository.save(wo), LocalDate.now());
    }

    // ------------------------------------------------------------------
    // Maintenance Calendar
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MaintenanceCalendarItemResponse> getCalendar(Integer year, Integer month, Long buildingId) {
        User actor = directoryAccess.currentActor();
        LocalDate today = LocalDate.now();
        int targetYear = year != null ? year : today.getYear();
        int targetMonth = month != null ? month : today.getMonthValue();
        if (targetYear < 2000 || targetYear > 2100) {
            throw new IllegalArgumentException("year must be between 2000 and 2100");
        }
        if (targetMonth < 1 || targetMonth > 12) {
            throw new IllegalArgumentException("month must be between 1 and 12");
        }

        YearMonth ym = YearMonth.of(targetYear, targetMonth);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<PreventiveWorkOrder> workOrders;
        List<PreventiveSchedule> activeSchedules;

        if ("STAFF".equals(actor.getRole())) {
            workOrders = (buildingId != null)
                    ? workOrderRepository.findByBuildingIdAndAssignedStaffIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
                            buildingId, actor.getId(), start, end)
                    : workOrderRepository.findByAssignedStaffIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
                            actor.getId(), start, end);
            activeSchedules = scheduleRepository.findByIsActiveTrueAndNextDueDateLessThanEqualOrderByNextDueDateAscIdAsc(end)
                    .stream()
                    .filter(s -> s.getAssignedStaff() != null && Objects.equals(s.getAssignedStaff().getId(), actor.getId()))
                    .filter(s -> buildingId == null || Objects.equals(s.getBuilding().getId(), buildingId))
                    .toList();
        } else if (isManagement(actor)) {
            if (buildingId != null) {
                directoryAccess.requireManagementAccess(actor, buildingId);
                workOrders = workOrderRepository.findByBuildingIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
                        buildingId, start, end);
                activeSchedules = scheduleRepository.findByBuildingIdAndIsActiveTrueOrderByNextDueDateAscIdAsc(buildingId);
            } else {
                List<Long> buildingIds = managedBuildingIds(actor);
                if (buildingIds.isEmpty()) {
                    return List.of();
                }
                workOrders = workOrderRepository.findByBuildingIdInAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
                        buildingIds, start, end);
                activeSchedules = scheduleRepository.findByBuildingIdInOrderByIsActiveDescNextDueDateAscIdDesc(buildingIds)
                        .stream()
                        .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                        .toList();
            }
        } else {
            throw new AccessDeniedException("Preventive maintenance calendar is restricted to managers and staff");
        }

        List<MaintenanceCalendarItemResponse> items = new ArrayList<>();
        Set<String> existingKeys = new HashSet<>();

        for (PreventiveWorkOrder wo : workOrders) {
            existingKeys.add(wo.getSchedule().getId() + "|" + wo.getScheduledDate());
            boolean overdue = wo.getStatus() != WorkOrderStatus.COMPLETED && wo.getScheduledDate().isBefore(today);
            items.add(new MaintenanceCalendarItemResponse(
                    wo.getId(),
                    wo.getSchedule().getId(),
                    wo.getBuilding().getId(),
                    wo.getBuilding().getName(),
                    wo.getTitleSnapshot(),
                    wo.getEquipmentSnapshot(),
                    wo.getScheduledDate(),
                    wo.getStatus().name(),
                    true,
                    overdue,
                    wo.getAssignedStaff() != null ? wo.getAssignedStaff().getName() : null,
                    wo.getSchedule().getRecurrencePattern()
            ));
        }

        // Include projected upcoming occurrences for active schedules inside the requested month
        for (PreventiveSchedule sched : activeSchedules) {
            LocalDate cursor = sched.getNextDueDate();
            int guard = 0;
            while (!cursor.isAfter(end) && guard < MAX_OCCURRENCES_PER_RUN) {
                guard++;
                if (!cursor.isBefore(start) && !existingKeys.contains(sched.getId() + "|" + cursor)) {
                    items.add(new MaintenanceCalendarItemResponse(
                            null,
                            sched.getId(),
                            sched.getBuilding().getId(),
                            sched.getBuilding().getName(),
                            sched.getTitle(),
                            sched.getEquipmentName(),
                            cursor,
                            "SCHEDULED",
                            false,
                            cursor.isBefore(today),
                            sched.getAssignedStaff() != null ? sched.getAssignedStaff().getName() : null,
                            sched.getRecurrencePattern()
                    ));
                }
                cursor = sched.getRecurrencePattern().nextDate(cursor);
            }
        }

        items.sort(Comparator.comparing(MaintenanceCalendarItemResponse::scheduledDate)
                .thenComparing(MaintenanceCalendarItemResponse::title, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private PreventiveSchedule findSchedule(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Preventive schedule not found with ID: " + scheduleId));
    }

    private PreventiveWorkOrder findWorkOrder(Long workOrderId) {
        return workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Preventive work order not found with ID: " + workOrderId));
    }

    private boolean isManagement(User actor) {
        return "ADMIN".equals(actor.getRole()) || "MANAGER".equals(actor.getRole());
    }

    private List<Long> managedBuildingIds(User actor) {
        return directoryAccess.accessibleBuildings(actor).stream()
                .filter(b -> directoryAccess.canManageBuilding(actor, b))
                .map(Building::getId)
                .toList();
    }

    private void requireWorkOrderAccess(User actor, PreventiveWorkOrder wo) {
        if ("STAFF".equals(actor.getRole())) {
            if (wo.getAssignedStaff() == null || !Objects.equals(wo.getAssignedStaff().getId(), actor.getId())) {
                throw new AccessDeniedException("You are not assigned to this maintenance work order");
            }
            return;
        }
        if (isManagement(actor)) {
            directoryAccess.requireManagementAccess(actor, wo.getBuilding().getId());
            return;
        }
        throw new AccessDeniedException("Access denied to maintenance work order");
    }

    private User resolveActiveStaff(Long staffId) {
        if (staffId == null) {
            return null;
        }
        User user = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user not found with ID: " + staffId));
        if (!"STAFF".equals(user.getRole()) || !Boolean.TRUE.equals(user.getIsActive())) {
            throw new IllegalArgumentException("Assigned user must be an active STAFF account");
        }
        return user;
    }

    private void validateStartDate(LocalDate startDate) {
        if (startDate == null || startDate.getYear() < 2000 || startDate.getYear() > 2100) {
            throw new IllegalArgumentException("startDate must have a year between 2000 and 2100");
        }
    }

    private void applyChecklistFields(InspectionChecklist checklist, PreventiveScheduleRequest request) {
        String defaultName = request.title().trim() + " Checklist";
        checklist.setName(request.checklistName() != null && !request.checklistName().isBlank()
                ? request.checklistName().trim()
                : defaultName);
        checklist.setDescription(trimToNull(request.checklistDescription()));

        checklist.getItems().clear();
        if (request.checklistItems() != null) {
            int order = 1;
            for (PreventiveScheduleRequest.ChecklistItemInput input : request.checklistItems()) {
                if (input == null || input.itemLabel() == null || input.itemLabel().isBlank()) {
                    continue;
                }
                InspectionChecklistItem item = new InspectionChecklistItem();
                item.setChecklist(checklist);
                item.setSortOrder(order++);
                item.setItemLabel(input.itemLabel().trim());
                item.setIsRequired(input.isRequired() != null ? input.isRequired() : Boolean.TRUE);
                checklist.getItems().add(item);
            }
        }
    }

    private void applyChecklistResults(
            PreventiveWorkOrder wo,
            List<ChecklistResultUpdateRequest.ChecklistItemResultInput> inputs) {
        Map<Long, WorkOrderChecklistResult> byId = new HashMap<>();
        for (WorkOrderChecklistResult r : wo.getChecklistResults()) {
            byId.put(r.getId(), r);
        }
        Instant now = Instant.now();
        for (ChecklistResultUpdateRequest.ChecklistItemResultInput input : inputs) {
            WorkOrderChecklistResult target = byId.get(input.resultId());
            if (target == null) {
                throw new IllegalArgumentException(
                        "Checklist result ID " + input.resultId() + " does not belong to this work order");
            }
            target.setResultStatus(input.resultStatus());
            target.setNotes(trimToNull(input.notes()));
            target.setUpdatedAt(now);
        }
    }

    private PreventiveScheduleResponse toScheduleResponse(PreventiveSchedule s) {
        InspectionChecklist checklist = s.getChecklist();
        List<ChecklistItemResponse> items = checklist != null && checklist.getItems() != null
                ? checklist.getItems().stream()
                        .map(i -> new ChecklistItemResponse(i.getId(), i.getSortOrder(), i.getItemLabel(), i.getIsRequired()))
                        .toList()
                : List.of();

        return new PreventiveScheduleResponse(
                s.getId(),
                s.getBuilding().getId(),
                s.getBuilding().getName(),
                s.getTitle(),
                s.getEquipmentName(),
                s.getDescription(),
                s.getRecurrencePattern(),
                s.getStartDate(),
                s.getNextDueDate(),
                s.getIsActive(),
                s.getAssignedStaff() != null ? s.getAssignedStaff().getId() : null,
                s.getAssignedStaff() != null ? s.getAssignedStaff().getName() : null,
                checklist != null ? checklist.getName() : null,
                checklist != null ? checklist.getDescription() : null,
                items,
                s.getCreatedBy() != null ? s.getCreatedBy().getName() : null,
                s.getUpdatedBy() != null ? s.getUpdatedBy().getName() : null,
                s.getCreatedAt(),
                s.getUpdatedAt()
        );
    }

    private PreventiveWorkOrderResponse toWorkOrderResponse(PreventiveWorkOrder wo, LocalDate today) {
        List<ChecklistResultResponse> results = wo.getChecklistResults() != null
                ? wo.getChecklistResults().stream()
                        .map(r -> new ChecklistResultResponse(
                                r.getId(),
                                r.getChecklistItem() != null ? r.getChecklistItem().getId() : null,
                                r.getSortOrder(),
                                r.getItemLabelSnapshot(),
                                r.getIsRequired(),
                                r.getResultStatus(),
                                r.getNotes(),
                                r.getUpdatedAt()))
                        .toList()
                : List.of();

        boolean overdue = wo.getStatus() != WorkOrderStatus.COMPLETED && wo.getScheduledDate().isBefore(today);

        return new PreventiveWorkOrderResponse(
                wo.getId(),
                wo.getSchedule().getId(),
                wo.getBuilding().getId(),
                wo.getBuilding().getName(),
                wo.getTitleSnapshot(),
                wo.getEquipmentSnapshot(),
                wo.getInstructionsSnapshot(),
                wo.getScheduledDate(),
                wo.getStatus(),
                overdue,
                wo.getAssignedStaff() != null ? wo.getAssignedStaff().getId() : null,
                wo.getAssignedStaff() != null ? wo.getAssignedStaff().getName() : null,
                wo.getCompletedBy() != null ? wo.getCompletedBy().getName() : null,
                wo.getCompletedAt(),
                wo.getCompletionNotes(),
                results,
                wo.getCreatedAt(),
                wo.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
