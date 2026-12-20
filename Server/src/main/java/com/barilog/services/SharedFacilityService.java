package com.barilog.services;

import com.barilog.dtos.request.FacilityBookingDecisionRequest;
import com.barilog.dtos.request.FacilityBookingRequest;
import com.barilog.dtos.request.FacilityRequest;
import com.barilog.dtos.response.DayAvailabilityResponse;
import com.barilog.dtos.response.FacilityAvailabilityResponse;
import com.barilog.dtos.response.FacilityBookingResponse;
import com.barilog.dtos.response.FacilityResponse;
import com.barilog.dtos.response.SlotAvailabilityResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.BuildingRepository;
import com.barilog.repositories.FacilityBookingRepository;
import com.barilog.repositories.SharedFacilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Shared Facility Booking (Feature 13).
 *
 *  - RESIDENT:        list active facilities of their building, see the availability
 *                     calendar, book a slot (instant or manager-approved), view and cancel
 *                     their own bookings.
 *  - MANAGER / ADMIN: maintain facilities for managed buildings, see all bookings, approve
 *                     or reject pending bookings, cancel bookings.
 *
 * Double bookings are blocked in the service and by SQLite triggers on active
 * (PENDING_APPROVAL / APPROVED) bookings, including FULL_DAY overlap.
 */
@Service
@RequiredArgsConstructor
public class SharedFacilityService {

    private static final Set<FacilityBookingStatus> ACTIVE_STATUSES =
            Set.of(FacilityBookingStatus.PENDING_APPROVAL, FacilityBookingStatus.APPROVED);
    private static final Set<FacilityBookingStatus> DECISION_STATUSES =
            Set.of(FacilityBookingStatus.APPROVED, FacilityBookingStatus.REJECTED);
    private static final long MAX_AVAILABILITY_DAYS = 62;

    private final SharedFacilityRepository facilityRepository;
    private final FacilityBookingRepository bookingRepository;
    private final BuildingRepository buildingRepository;
    private final DirectoryAccessService access;
    private final NotificationService notificationService;

    // ---------------------------------------------------------------------
    // Facilities
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<FacilityResponse> listFacilities(Long buildingId) {
        User actor = access.currentActor();
        requireBookingRole(actor);

        List<SharedFacility> facilities;
        if (buildingId != null) {
            Building building = access.requireReadAccess(actor, buildingId);
            boolean management = isManagement(actor) && access.canManageBuilding(actor, building);
            facilities = management
                    ? facilityRepository.findByBuildingIdOrderByNameAscIdAsc(buildingId)
                    : facilityRepository.findByBuildingIdAndActiveTrueOrderByNameAscIdAsc(buildingId);
        } else if (isManagement(actor)) {
            List<Long> managedIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            facilities = managedIds.isEmpty() ? List.of()
                    : facilityRepository.findByBuildingIdInOrderByBuildingIdAscNameAscIdAsc(managedIds);
        } else {
            List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                    .map(Building::getId)
                    .toList();
            facilities = buildingIds.isEmpty() ? List.of()
                    : facilityRepository.findByBuildingIdInAndActiveTrueOrderByBuildingIdAscNameAscIdAsc(buildingIds);
        }
        return facilities.stream().map(this::toFacilityResponse).toList();
    }

    @Transactional
    public FacilityResponse createFacility(FacilityRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        if (request.getBuildingId() == null) {
            throw new IllegalArgumentException("Building is required");
        }
        Building building = buildingRepository.findById(request.getBuildingId())
                .orElseThrow(() -> new ResourceNotFoundException("Building not found with ID: " + request.getBuildingId()));
        if (!access.canManageBuilding(actor, building)) {
            throw new AccessDeniedException("You cannot manage facilities for this building");
        }

        SharedFacility facility = new SharedFacility();
        facility.setBuilding(building);
        facility.setActive(true);
        applyFacilityRequest(facility, request);
        return toFacilityResponse(facilityRepository.save(facility));
    }

    @Transactional
    public FacilityResponse updateFacility(Long id, FacilityRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        SharedFacility facility = findFacility(id);
        if (!access.canManageBuilding(actor, facility.getBuilding())) {
            throw new AccessDeniedException("You cannot manage facilities for this building");
        }
        applyFacilityRequest(facility, request);
        return toFacilityResponse(facilityRepository.save(facility));
    }

    @Transactional
    public FacilityResponse setFacilityActive(Long id, boolean active) {
        User actor = access.currentActor();
        requireManagement(actor);
        SharedFacility facility = findFacility(id);
        if (!access.canManageBuilding(actor, facility.getBuilding())) {
            throw new AccessDeniedException("You cannot manage facilities for this building");
        }
        facility.setActive(active);
        return toFacilityResponse(facilityRepository.save(facility));
    }

    // ---------------------------------------------------------------------
    // Availability calendar
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public FacilityAvailabilityResponse getAvailability(Long facilityId, LocalDate from, LocalDate to) {
        User actor = access.currentActor();
        requireBookingRole(actor);
        SharedFacility facility = findFacility(facilityId);
        access.requireReadAccess(actor, facility.getBuilding().getId());

        LocalDate start = from != null ? from : LocalDate.now();
        LocalDate end = to != null ? to : start;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Availability end date cannot be before the start date");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_AVAILABILITY_DAYS) {
            throw new IllegalArgumentException("Availability range can cover at most " + (MAX_AVAILABILITY_DAYS + 1) + " days");
        }

        List<FacilityBooking> activeBookings = bookingRepository
                .findByFacilityIdAndBookingDateBetweenAndStatusInOrderByBookingDateAscSlotAsc(
                        facilityId, start, end, ACTIVE_STATUSES);

        List<DayAvailabilityResponse> days = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            LocalDate current = date;
            List<FacilityBooking> dayBookings = activeBookings.stream()
                    .filter(b -> current.equals(b.getBookingDate()))
                    .toList();

            List<SlotAvailabilityResponse> slots = new ArrayList<>();
            for (BookingSlot slot : BookingSlot.values()) {
                FacilityBooking conflict = dayBookings.stream()
                        .filter(b -> slot.overlaps(b.getSlot()))
                        .findFirst()
                        .orElse(null);
                SlotAvailabilityResponse slotResponse = new SlotAvailabilityResponse();
                slotResponse.setSlot(slot);
                slotResponse.setLabel(slot.getLabel());
                slotResponse.setStartTime(slot.getStartTime());
                slotResponse.setEndTime(slot.getEndTime());
                slotResponse.setAvailable(conflict == null);
                if (conflict != null) {
                    slotResponse.setBookingId(conflict.getId());
                    slotResponse.setBookingStatus(conflict.getStatus());
                    slotResponse.setMine(isBookedBy(conflict, actor));
                }
                slots.add(slotResponse);
            }

            DayAvailabilityResponse day = new DayAvailabilityResponse();
            day.setDate(date);
            day.setDayOfWeek(date.getDayOfWeek().name());
            day.setWeekend(isWeekend(date));
            day.setSlots(slots);
            days.add(day);
        }

        FacilityAvailabilityResponse response = new FacilityAvailabilityResponse();
        response.setFacilityId(facility.getId());
        response.setFacilityName(facility.getName());
        response.setFrom(start);
        response.setTo(end);
        response.setDays(days);
        return response;
    }

    // ---------------------------------------------------------------------
    // Bookings
    // ---------------------------------------------------------------------

    @Transactional
    public synchronized FacilityBookingResponse createBooking(FacilityBookingRequest request) {
        User actor = access.currentActor();
        if (!isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Only residents can book shared facilities");
        }
        SharedFacility facility = findFacility(request.getFacilityId());
        if (!Boolean.TRUE.equals(facility.getActive())) {
            throw new IllegalArgumentException("This facility is currently inactive");
        }
        access.requireReadAccess(actor, facility.getBuilding().getId());

        LocalDate date = request.getBookingDate();
        if (date.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Booking date cannot be in the past");
        }
        BookingSlot slot = request.getSlot();
        if (slot == null) {
            throw new IllegalArgumentException("Choose a slot");
        }
        int guestCount = request.getGuestCount() == null ? 1 : request.getGuestCount();
        if (guestCount < 1) {
            throw new IllegalArgumentException("Guest count must be at least 1");
        }
        if (guestCount > facility.getCapacity()) {
            throw new IllegalArgumentException(
                    "Guest count exceeds the facility capacity of " + facility.getCapacity());
        }
        String purpose = request.getPurpose() == null ? "" : request.getPurpose().trim();
        if (purpose.isEmpty()) {
            throw new IllegalArgumentException("Tell the manager what the booking is for");
        }
        if (purpose.length() > 500) {
            throw new IllegalArgumentException("Purpose must be at most 500 characters");
        }

        // Prevent double bookings: any active booking on an overlapping slot blocks this one.
        List<FacilityBooking> dayBookings = bookingRepository
                .findByFacilityIdAndBookingDateAndStatusIn(facility.getId(), date, ACTIVE_STATUSES);
        boolean conflict = dayBookings.stream().anyMatch(b -> slot.overlaps(b.getSlot()));
        if (conflict) {
            throw new DuplicateResourceException("This slot is already booked for the selected date");
        }

        // Booking rule: weekend bookings are limited per resident per building per month.
        if (isWeekend(date)) {
            int limit = facility.getMaxWeekendBookingsPerMonth() == null
                    ? 1 : facility.getMaxWeekendBookingsPerMonth();
            if (limit <= 0) {
                throw new IllegalArgumentException("Weekend bookings are not allowed for this facility");
            }
            LocalDate monthStart = date.withDayOfMonth(1);
            LocalDate monthEnd = date.withDayOfMonth(date.lengthOfMonth());
            long weekendCount = bookingRepository
                    .findByBookedByIdAndFacilityBuildingIdAndBookingDateBetweenAndStatusIn(
                            actor.getId(), facility.getBuilding().getId(), monthStart, monthEnd, ACTIVE_STATUSES)
                    .stream()
                    .filter(b -> isWeekend(b.getBookingDate()))
                    .count();
            if (weekendCount >= limit) {
                throw new IllegalArgumentException("Weekend booking limit reached: at most " + limit
                        + " weekend booking" + (limit == 1 ? "" : "s") + " per month for this building");
            }
        }

        FacilityBooking booking = new FacilityBooking();
        booking.setFacility(facility);
        booking.setBookedBy(actor);
        booking.setBookingDate(date);
        booking.setSlot(slot);
        booking.setGuestCount(guestCount);
        booking.setPurpose(purpose);
        booking.setCleaningFee(facility.getCleaningFee() == null ? BigDecimal.ZERO : facility.getCleaningFee());
        booking.setStatus(Boolean.TRUE.equals(facility.getRequiresApproval())
                ? FacilityBookingStatus.PENDING_APPROVAL
                : FacilityBookingStatus.APPROVED);
        FacilityBooking saved = bookingRepository.save(booking);
        if (saved.getStatus() == FacilityBookingStatus.APPROVED) {
            notificationService.notifyUser(
                    actor,
                    facility.getBuilding(),
                    NotificationCategory.BOOKING_CONFIRMATION,
                    "Booking confirmed: " + facility.getName(),
                    "Your reservation for " + facility.getName() + " on " + date + " (" + slot + ") is confirmed.",
                    "/facilities",
                    NotificationPriority.NORMAL,
                    null
            );
        }
        return toBookingResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<FacilityBookingResponse> listBookings(Long facilityId) {
        User actor = access.currentActor();
        requireBookingRole(actor);

        List<FacilityBooking> bookings;
        if (isRole(actor, "RESIDENT")) {
            bookings = bookingRepository.findByBookedByIdOrderByBookingDateDescCreatedAtDescIdDesc(actor.getId());
        } else {
            List<Long> managedIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            bookings = managedIds.isEmpty() ? List.of()
                    : bookingRepository.findByFacilityBuildingIdInOrderByBookingDateDescCreatedAtDescIdDesc(managedIds);
        }
        return bookings.stream()
                .filter(b -> facilityId == null || Objects.equals(b.getFacility().getId(), facilityId))
                .map(this::toBookingResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public FacilityBookingResponse getBooking(Long id) {
        User actor = access.currentActor();
        FacilityBooking booking = findBooking(id);
        requireView(actor, booking);
        return toBookingResponse(booking);
    }

    @Transactional
    public FacilityBookingResponse decideBooking(Long id, FacilityBookingDecisionRequest request) {
        User actor = access.currentActor();
        requireManagement(actor);
        FacilityBooking booking = findBooking(id);
        if (!access.canManageBuilding(actor, booking.getFacility().getBuilding())) {
            throw new AccessDeniedException("You cannot manage bookings for this building");
        }
        if (booking.getStatus() != FacilityBookingStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Only pending bookings can be approved or rejected");
        }
        FacilityBookingStatus target = request.getStatus();
        if (target == null || !DECISION_STATUSES.contains(target)) {
            throw new IllegalArgumentException("Decision must be APPROVED or REJECTED");
        }
        booking.setStatus(target);
        booking.setDecisionNote(blankToNull(request.getNote()));
        booking.setDecidedBy(actor);
        booking.setDecidedAt(Instant.now());
        FacilityBooking saved = bookingRepository.save(booking);
        notificationService.notifyUser(
                saved.getBookedBy(),
                saved.getFacility().getBuilding(),
                NotificationCategory.BOOKING_CONFIRMATION,
                "Facility booking " + (target == FacilityBookingStatus.APPROVED ? "approved" : "rejected")
                        + ": " + saved.getFacility().getName(),
                "Your booking for " + saved.getFacility().getName() + " on " + saved.getBookingDate()
                        + " (" + saved.getSlot() + ") was " + target.name().toLowerCase() + ".",
                "/facilities",
                target == FacilityBookingStatus.APPROVED ? NotificationPriority.NORMAL : NotificationPriority.HIGH,
                null
        );
        return toBookingResponse(saved);
    }

    @Transactional
    public FacilityBookingResponse cancelBooking(Long id) {
        User actor = access.currentActor();
        FacilityBooking booking = findBooking(id);
        boolean owner = isRole(actor, "RESIDENT") && isBookedBy(booking, actor);
        boolean management = isManagement(actor)
                && access.canManageBuilding(actor, booking.getFacility().getBuilding());
        if (!owner && !management) {
            throw new AccessDeniedException("You cannot cancel this booking");
        }
        if (!ACTIVE_STATUSES.contains(booking.getStatus())) {
            throw new IllegalArgumentException("Only pending or approved bookings can be cancelled");
        }
        booking.setStatus(FacilityBookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        return toBookingResponse(bookingRepository.save(booking));
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private void applyFacilityRequest(SharedFacility facility, FacilityRequest request) {
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Facility name is required");
        }
        if (name.length() > 120) {
            throw new IllegalArgumentException("Facility name must be at most 120 characters");
        }
        if (request.getFacilityType() == null) {
            throw new IllegalArgumentException("Choose a facility type");
        }
        if (request.getCapacity() == null || request.getCapacity() < 1 || request.getCapacity() > 1000) {
            throw new IllegalArgumentException("Capacity must be between 1 and 1000");
        }
        BigDecimal fee = request.getCleaningFee() == null ? BigDecimal.ZERO : request.getCleaningFee();
        if (fee.signum() < 0) {
            throw new IllegalArgumentException("Cleaning fee cannot be negative");
        }
        int weekendLimit = request.getMaxWeekendBookingsPerMonth() == null
                ? 1 : request.getMaxWeekendBookingsPerMonth();
        if (weekendLimit < 0) {
            throw new IllegalArgumentException("Weekend booking limit cannot be negative");
        }
        String description = blankToNull(request.getDescription());
        if (description != null && description.length() > 500) {
            throw new IllegalArgumentException("Description must be at most 500 characters");
        }

        facility.setName(name);
        facility.setFacilityType(request.getFacilityType());
        facility.setDescription(description);
        facility.setCapacity(request.getCapacity());
        facility.setCleaningFee(fee);
        facility.setRequiresApproval(request.getRequiresApproval() == null ? true : request.getRequiresApproval());
        facility.setMaxWeekendBookingsPerMonth(weekendLimit);
        if (request.getActive() != null) {
            facility.setActive(request.getActive());
        }
    }

    private SharedFacility findFacility(Long id) {
        return facilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found with ID: " + id));
    }

    private FacilityBooking findBooking(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility booking not found with ID: " + id));
    }

    private void requireView(User actor, FacilityBooking booking) {
        boolean owner = isRole(actor, "RESIDENT") && isBookedBy(booking, actor);
        boolean management = isManagement(actor)
                && access.canManageBuilding(actor, booking.getFacility().getBuilding());
        if (!owner && !management) {
            throw new AccessDeniedException("You do not have access to this facility booking");
        }
    }

    private void requireBookingRole(User actor) {
        if (!isManagement(actor) && !isRole(actor, "RESIDENT")) {
            throw new AccessDeniedException("Shared facility booking is not available for your role");
        }
    }

    private void requireManagement(User actor) {
        if (!isManagement(actor)) {
            throw new AccessDeniedException("Only managers and admins can manage shared facilities");
        }
    }

    private boolean isBookedBy(FacilityBooking booking, User actor) {
        return booking.getBookedBy() != null && Objects.equals(booking.getBookedBy().getId(), actor.getId());
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private FacilityResponse toFacilityResponse(SharedFacility facility) {
        FacilityResponse response = new FacilityResponse();
        response.setId(facility.getId());
        response.setBuildingId(facility.getBuilding().getId());
        response.setBuildingName(facility.getBuilding().getName());
        response.setName(facility.getName());
        response.setFacilityType(facility.getFacilityType());
        response.setDescription(facility.getDescription());
        response.setCapacity(facility.getCapacity());
        response.setCleaningFee(facility.getCleaningFee());
        response.setRequiresApproval(facility.getRequiresApproval());
        response.setMaxWeekendBookingsPerMonth(facility.getMaxWeekendBookingsPerMonth());
        response.setActive(facility.getActive());
        response.setCreatedAt(facility.getCreatedAt());
        response.setUpdatedAt(facility.getUpdatedAt());
        return response;
    }

    private FacilityBookingResponse toBookingResponse(FacilityBooking booking) {
        SharedFacility facility = booking.getFacility();
        FacilityBookingResponse response = new FacilityBookingResponse();
        response.setId(booking.getId());
        response.setFacilityId(facility.getId());
        response.setFacilityName(facility.getName());
        response.setFacilityType(facility.getFacilityType());
        response.setBuildingId(facility.getBuilding().getId());
        response.setBuildingName(facility.getBuilding().getName());
        response.setBookedById(booking.getBookedBy().getId());
        response.setBookedByName(booking.getBookedBy().getName());
        response.setBookingDate(booking.getBookingDate());
        response.setSlot(booking.getSlot());
        response.setStartTime(booking.getSlot().getStartTime());
        response.setEndTime(booking.getSlot().getEndTime());
        response.setStatus(booking.getStatus());
        response.setGuestCount(booking.getGuestCount());
        response.setPurpose(booking.getPurpose());
        response.setCleaningFee(booking.getCleaningFee());
        response.setDecisionNote(booking.getDecisionNote());
        response.setDecidedByName(booking.getDecidedBy() != null ? booking.getDecidedBy().getName() : null);
        response.setDecidedAt(booking.getDecidedAt());
        response.setCancelledAt(booking.getCancelledAt());
        response.setCreatedAt(booking.getCreatedAt());
        response.setUpdatedAt(booking.getUpdatedAt());
        response.setWeekend(isWeekend(booking.getBookingDate()));
        return response;
    }
}
