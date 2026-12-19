package com.barilog.services;

import com.barilog.dtos.request.ParcelCollectRequest;
import com.barilog.dtos.request.ParcelRequest;
import com.barilog.dtos.response.ParcelResponse;
import com.barilog.dtos.response.ParcelUnitResponse;
import com.barilog.entities.Apartment;
import com.barilog.entities.Building;
import com.barilog.entities.Parcel;
import com.barilog.entities.ParcelStatus;
import com.barilog.entities.User;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.mappers.ParcelMapper;
import com.barilog.repositories.ApartmentRepository;
import com.barilog.repositories.BuildingSecurityAssignmentRepository;
import com.barilog.repositories.ParcelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Parcel Register: parcels logged at the security desk and collected by residents.
 *
 * Who sees what:
 *  - SECURITY:        logs parcels for flats in assigned buildings, lists those buildings' parcels,
 *                     enters the pickup code the resident gives to mark the parcel collected.
 *                     Never sees pickup codes in the list.
 *  - RESIDENT:        sees only their own parcels and the pickup code while a parcel waits at the desk
 *  - MANAGER / ADMIN: read-only view of parcels in the buildings they manage, without pickup codes
 */
@Service
@RequiredArgsConstructor
public class ParcelService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final ParcelRepository parcelRepository;
    private final ApartmentRepository apartmentRepository;
    private final BuildingSecurityAssignmentRepository securityAssignmentRepository;
    private final DirectoryAccessService access;
    private final ParcelMapper parcelMapper;

    // ---------------------------------------------------------------------
    // Security: flats they can log a parcel for
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ParcelUnitResponse> listUnits() {
        User guard = requireSecurity();
        List<Long> buildingIds = assignedBuildingIds(guard);
        if (buildingIds.isEmpty()) {
            return List.of();
        }
        return buildingIds.stream()
                .flatMap(id -> apartmentRepository.findByBuildingId(id).stream())
                .filter(access::eligible)
                .map(a -> new ParcelUnitResponse(
                        a.getBuilding().getId(),
                        a.getBuilding().getName(),
                        a.getId(),
                        a.getUnitNumber(),
                        a.getFloor() != null ? a.getFloor().getFloorNumber() : null,
                        a.getCurrentResident().getId(),
                        a.getCurrentResident().getName()))
                .sorted(Comparator
                        .comparing(ParcelUnitResponse::buildingName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ParcelUnitResponse::unitNumber, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ---------------------------------------------------------------------
    // Security: log a parcel at the desk
    // ---------------------------------------------------------------------

    @Transactional
    public ParcelResponse logParcel(ParcelRequest request) {
        User guard = requireSecurity();
        List<Long> buildingIds = assignedBuildingIds(guard);
        if (buildingIds.isEmpty()) {
            throw new AccessDeniedException("You are not assigned to any building");
        }

        Apartment apartment = apartmentRepository.findById(request.getApartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Flat not found with ID: " + request.getApartmentId()));
        if (!buildingIds.contains(apartment.getBuilding().getId())) {
            throw new AccessDeniedException("This flat is not in one of your assigned buildings");
        }
        if (!access.eligible(apartment)) {
            throw new IllegalArgumentException("This flat has no current resident to collect the parcel. Please contact the manager.");
        }

        Parcel parcel = new Parcel();
        parcel.setBuilding(apartment.getBuilding());
        parcel.setApartment(apartment);
        parcel.setUnitNumberSnapshot(apartment.getUnitNumber());
        parcel.setResident(apartment.getCurrentResident());
        parcel.setCourierName(request.getCourierName().trim());
        parcel.setDescription(blankToNull(request.getDescription()));
        parcel.setStatus(ParcelStatus.RECEIVED);
        parcel.setLoggedBy(guard);
        parcel.setReceivedAt(Instant.now());
        parcel.setPickupCode(generateUniqueCode(apartment.getBuilding().getId()));

        return toResponse(parcelRepository.save(parcel), guard);
    }

    // ---------------------------------------------------------------------
    // Security: resident gives the pickup code and takes the parcel
    // ---------------------------------------------------------------------

    @Transactional
    public ParcelResponse collectParcel(ParcelCollectRequest request) {
        User guard = requireSecurity();
        List<Long> buildingIds = assignedBuildingIds(guard);
        if (buildingIds.isEmpty()) {
            throw new AccessDeniedException("You are not assigned to any building");
        }

        List<Parcel> matches = parcelRepository.findByBuildingIdInAndPickupCodeAndStatus(
                buildingIds, request.getCode(), ParcelStatus.RECEIVED);
        if (matches.isEmpty()) {
            throw new ResourceNotFoundException("Code not valid. No waiting parcel in your building has this pickup code.");
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException("This code matches parcels in more than one of your buildings. Please contact the manager.");
        }

        Parcel parcel = matches.get(0);
        parcel.setStatus(ParcelStatus.COLLECTED);
        parcel.setCollectedBy(guard);
        parcel.setCollectedAt(Instant.now());
        return toResponse(parcelRepository.save(parcel), guard);
    }

    // ---------------------------------------------------------------------
    // List: scoped by role
    // ---------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ParcelResponse> listParcels() {
        User actor = access.currentActor();
        List<Parcel> parcels;

        if (isRole(actor, "RESIDENT")) {
            parcels = parcelRepository.findByResidentIdOrderByReceivedAtDescIdDesc(actor.getId());
        } else if (isManagement(actor)) {
            List<Long> buildingIds = access.accessibleBuildings(actor).stream()
                    .filter(b -> access.canManageBuilding(actor, b))
                    .map(Building::getId)
                    .toList();
            parcels = buildingIds.isEmpty() ? List.of()
                    : parcelRepository.findByBuildingIdInOrderByReceivedAtDescIdDesc(buildingIds);
        } else if (isRole(actor, "SECURITY")) {
            List<Long> buildingIds = assignedBuildingIds(actor);
            parcels = buildingIds.isEmpty() ? List.of()
                    : parcelRepository.findByBuildingIdInOrderByReceivedAtDescIdDesc(buildingIds);
        } else {
            throw new AccessDeniedException("Parcel Register is not available for your role");
        }

        return parcels.stream().map(p -> toResponse(p, actor)).toList();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private ParcelResponse toResponse(Parcel parcel, User viewer) {
        ParcelResponse response = parcelMapper.toResponse(parcel);
        boolean isRecipient = Objects.equals(parcel.getResident().getId(), viewer.getId());
        // The pickup code is shown only to the resident, and only while the parcel is waiting.
        if (isRecipient && parcel.getStatus() == ParcelStatus.RECEIVED) {
            response.setPickupCode(parcel.getPickupCode());
        }
        return response;
    }

    private String generateUniqueCode(Long buildingId) {
        for (int attempt = 0; attempt < 200; attempt++) {
            String code = String.format("%04d", RANDOM.nextInt(10000));
            if (!parcelRepository.existsByBuildingIdAndPickupCodeAndStatus(
                    buildingId, code, ParcelStatus.RECEIVED)) {
                return code;
            }
        }
        throw new IllegalArgumentException("Could not generate a unique pickup code right now. Please try again.");
    }

    private List<Long> assignedBuildingIds(User guard) {
        return securityAssignmentRepository.findByIdSecurityUserId(guard.getId()).stream()
                .map(a -> a.getId().getBuildingId())
                .toList();
    }

    private User requireSecurity() {
        User actor = access.currentActor();
        if (!isRole(actor, "SECURITY")) {
            throw new AccessDeniedException("Only security personnel can log or hand over parcels");
        }
        return actor;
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
