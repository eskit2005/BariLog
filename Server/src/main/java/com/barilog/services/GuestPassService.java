package com.barilog.services;

import com.barilog.dtos.request.GuestCodeVerifyRequest;
import com.barilog.dtos.request.GuestPassDecisionRequest;
import com.barilog.dtos.request.GuestPassRequest;
import com.barilog.dtos.response.GuestPassResponse;
import com.barilog.dtos.response.GuestVerificationResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.GuestPassMapper;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.BuildingSecurityAssignmentRepository;
import com.barilog.repositories.GuestPassRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Guest Ashbe: visitor pre-approval and gate entry.
 *
 * Who sees what:
 *  - RESIDENT:           creates requests, sees only their own, is the only one who sees the code, can cancel
 *  - MANAGER / ADMIN:    sees requests for the buildings they manage, approves or denies, never sees the code
 *  - SECURITY:           never sees codes; enters the code the guest gives at the gate, which verifies
 *                        and checks the guest in, and gets back only the flat and floor
 */
@Service
@RequiredArgsConstructor
public class GuestPassService {

    private static final int MAX_DAYS_AHEAD = 30;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GuestPassRepository guestPassRepository;
    private final ApartmentRepository apartmentRepository;
    private final BuildingSecurityAssignmentRepository securityAssignmentRepository;
    private final DirectoryAccessService access;
    private final GuestPassMapper guestPassMapper;
    private final NotificationService notificationService;

    // ---------------------------------------------------------------------
    // Resident: submit a request
    // ---------------------------------------------------------------------

    @Transactional
    public GuestPassResponse createRequest(GuestPassRequest request) {
        User resident = access.currentActor();
        if (!isRole(resident, "RESIDENT")) {
            throw new AccessDeniedException("Only residents can request guest passes");
        }

        LocalDate today = LocalDate.now();
        if (request.getVisitDate().isBefore(today)) {
            throw new IllegalArgumentException("Visit date cannot be in the past");
        }
        if (request.getVisitDate().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new IllegalArgumentException("Guest passes can be requested at most " + MAX_DAYS_AHEAD + " days ahead");
        }

        Apartment apartment = resolveResidentApartment(resident, request.getApartmentId());

        GuestPass pass = new GuestPass();
        pass.setBuilding(apartment.getBuilding());
        pass.setApartment(apartment);
        pass.setUnitNumberSnapshot(apartment.getUnitNumber());
        pass.setResident(resident);
        pass.setGuestName(request.getGuestName().trim());
        pass.setNumberOfGuests(request.getNumberOfGuests());
        pass.setVisitDate(request.getVisitDate());
        pass.setExpectedTime(blankToNull(request.getExpectedTime()));
        pass.setStatus(GuestPassStatus.PENDING);

        return toResponse(guestPassRepository.save(pass), resident);
    }

    // ---------------------------------------------------------------------
    // List: scoped by role
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<GuestPassResponse> listPasses() {
        User actor = access.currentActor();
        List<GuestPass> passes;

        if (isRole(actor, "RESIDENT")) {
            passes = guestPassRepository.findByResidentIdOrderByVisitDateDescIdDesc(actor.getId());
        } else if (isManagement(actor)) {
            List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            passes = buildingIds.isEmpty() ? List.of()
                    : guestPassRepository.findByBuildingIdInOrderByVisitDateDescIdDesc(buildingIds);
        } else if (isRole(actor, "SECURITY")) {
            List<Long> buildingIds = assignedBuildingIds(actor);
            passes = buildingIds.isEmpty() ? List.of()
                    : guestPassRepository.findByBuildingIdInOrderByVisitDateDescIdDesc(buildingIds);
        } else {
            throw new AccessDeniedException("Guest Ashbe is not available for your role");
        }

        return passes.stream().map(p -> toResponse(p, actor)).toList();
    }

    // ---------------------------------------------------------------------
    // Manager: approve or deny
    // ---------------------------------------------------------------------

    @Transactional
    public GuestPassResponse decide(Long id, GuestPassDecisionRequest request) {
        User manager = access.currentActor();
        GuestPass pass = findPass(id);

        if (!isManagement(manager) || !access.canManageBuilding(manager, pass.getBuilding())) {
            throw new AccessDeniedException("You do not manage this building");
        }
        if (pass.getStatus() != GuestPassStatus.PENDING) {
            throw new IllegalArgumentException("Only pending requests can be approved or denied");
        }

        if (Boolean.TRUE.equals(request.getApprove())) {
            if (pass.getVisitDate().isBefore(LocalDate.now())) {
                throw new IllegalArgumentException("This visit date has already passed");
            }
            pass.setStatus(GuestPassStatus.APPROVED);
            pass.setAccessCode(generateUniqueCode(pass.getBuilding().getId(), pass.getVisitDate()));
        } else {
            pass.setStatus(GuestPassStatus.DENIED);
            pass.setAccessCode(null);
        }
        pass.setDecisionNote(blankToNull(request.getNote()));
        pass.setDecidedBy(manager);
        pass.setDecidedAt(Instant.now());

        return toResponse(guestPassRepository.save(pass), manager);
    }

    // ---------------------------------------------------------------------
    // Resident: cancel their own pass before the guest arrives
    // ---------------------------------------------------------------------

    @Transactional
    public GuestPassResponse cancel(Long id) {
        User resident = access.currentActor();
        GuestPass pass = findPass(id);

        if (!Objects.equals(pass.getResident().getId(), resident.getId())) {
            throw new AccessDeniedException("You can only cancel your own guest passes");
        }
        if (pass.getStatus() != GuestPassStatus.PENDING && pass.getStatus() != GuestPassStatus.APPROVED) {
            throw new IllegalArgumentException("Only pending or approved passes can be cancelled");
        }

        pass.setStatus(GuestPassStatus.CANCELLED);
        pass.setAccessCode(null);
        return toResponse(guestPassRepository.save(pass), resident);
    }

    // ---------------------------------------------------------------------
    // Security: verify a code at the gate, then check the guest in
    // ---------------------------------------------------------------------

    @Transactional
    public GuestVerificationResponse verifyAndCheckIn(GuestCodeVerifyRequest request) {
        User guard = requireSecurity();
        List<Long> buildingIds = assignedBuildingIds(guard);
        if (buildingIds.isEmpty()) {
            throw new AccessDeniedException("You are not assigned to any building");
        }

        List<GuestPass> matches = guestPassRepository.findByBuildingIdInAndVisitDateAndAccessCodeAndStatus(
                buildingIds, LocalDate.now(), request.getCode(), GuestPassStatus.APPROVED);

        if (matches.isEmpty()) {
            throw new ResourceNotFoundException("Code not valid. No approved guest is expected today with this code.");
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException("This code matches guests in more than one of your buildings. Please contact the manager.");
        }

        GuestPass pass = matches.get(0);
        pass.setStatus(GuestPassStatus.CHECKED_IN);
        pass.setCheckedInBy(guard);
        pass.setCheckedInAt(Instant.now());
        guestPassRepository.save(pass);

        notificationService.notifyUser(
                pass.getResident(),
                pass.getBuilding(),
                NotificationCategory.VISITOR_ARRIVAL,
                "Visitor arrived: " + pass.getGuestName(),
                pass.getGuestName() + " has checked in at the gate for Unit " + pass.getUnitNumberSnapshot() + ".",
                "/guests",
                NotificationPriority.NORMAL,
                null
        );

        Integer floorNumber = pass.getApartment().getFloor() != null
                ? pass.getApartment().getFloor().getFloorNumber()
                : null;
        return new GuestVerificationResponse("Guest Verified!", pass.getUnitNumberSnapshot(), floorNumber);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private GuestPassResponse toResponse(GuestPass pass, User viewer) {
        GuestPassResponse response = guestPassMapper.toResponse(pass);
        response.setExpired(pass.getStatus() == GuestPassStatus.APPROVED
                && pass.getVisitDate().isBefore(LocalDate.now()));

        boolean codeIsLive = pass.getStatus() == GuestPassStatus.APPROVED;
        boolean isRequester = Objects.equals(pass.getResident().getId(), viewer.getId());

        // The code is shown only to the resident who asked. Security learns it from the guest at the gate.
        if (codeIsLive && isRequester) {
            response.setAccessCode(pass.getAccessCode());
        }
        return response;
    }

    private Apartment resolveResidentApartment(User resident, Long apartmentId) {
        List<Apartment> homes = apartmentRepository.findByCurrentResidentId(resident.getId()).stream()
                .filter(access::eligible)
                .toList();

        if (homes.isEmpty()) {
            throw new IllegalArgumentException("You need to be assigned to a flat before requesting a guest pass. Please contact your building manager.");
        }
        if (apartmentId != null) {
            return homes.stream()
                    .filter(a -> Objects.equals(a.getId(), apartmentId))
                    .findFirst()
                    .orElseThrow(() -> new AccessDeniedException("You do not live in this flat"));
        }
        if (homes.size() > 1) {
            throw new IllegalArgumentException("You live in more than one flat. Please choose which flat the guest is visiting.");
        }
        return homes.get(0);
    }

    private String generateUniqueCode(Long buildingId, LocalDate visitDate) {
        for (int attempt = 0; attempt < 200; attempt++) {
            String code = String.format("%03d", RANDOM.nextInt(1000));
            if (!guestPassRepository.existsByBuildingIdAndVisitDateAndAccessCodeAndStatus(
                    buildingId, visitDate, code, GuestPassStatus.APPROVED)) {
                return code;
            }
        }
        throw new IllegalArgumentException("Could not generate a unique gate code for this date. Please try again.");
    }

    private List<Long> assignedBuildingIds(User guard) {
        return securityAssignmentRepository.findByIdSecurityUserId(guard.getId()).stream()
                .map(a -> a.getId().getBuildingId())
                .toList();
    }

    private User requireSecurity() {
        User actor = access.currentActor();
        if (!isRole(actor, "SECURITY")) {
            throw new AccessDeniedException("Only security personnel can verify guest codes");
        }
        return actor;
    }

    private GuestPass findPass(Long id) {
        return guestPassRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Guest pass not found with ID: " + id));
    }

    private boolean isManagement(User user) {
        return isRole(user, "MANAGER") || isRole(user, "ADMIN");
    }

    private boolean isRole(User user, String role) {
        return role.equals(user.getRole());
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
