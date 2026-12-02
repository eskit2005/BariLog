package com.barilog.services;

import com.barilog.dtos.request.InspectionScheduleRequest;
import com.barilog.dtos.request.OccupancyUpdateRequest;
import com.barilog.dtos.request.ResidentProfileRequest;
import com.barilog.dtos.request.TenancyAgreementRequest;
import com.barilog.dtos.request.TenancyTerminationRequest;
import com.barilog.dtos.response.ResidentProfileResponse;
import com.barilog.dtos.response.TenancyAgreementResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.exceptions.ResourceNotFoundException;
import com.barilog.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ResidencyService {

    private static final Set<String> VALID_INSPECTION_STATUSES = Set.of("PENDING", "SCHEDULED", "COMPLETED");

    private final ResidentProfileRepository residentProfileRepository;
    private final TenancyAgreementRepository tenancyAgreementRepository;
    private final ResidentRepository residentRepository;
    private final UserRepository userRepository;
    private final BuildingRepository buildingRepository;
    private final ApartmentRepository apartmentRepository;
    private final ApartmentService apartmentService;
    private final DirectoryAccessService directoryAccess;
    private final PasswordEncoder passwordEncoder;

    // -------------------------------------------------------------------------
    // Resident Profiles
    // -------------------------------------------------------------------------

    @Transactional
    public ResidentProfileResponse createResidentProfile(ResidentProfileRequest request) {
        if (request.getBuildingId() == null) {
            throw new IllegalArgumentException("Building ID is required");
        }
        User actor = directoryAccess.currentActor();
        Building building = directoryAccess.requireManagementAccess(actor, request.getBuildingId());

        String classification = normalizeClassification(request.getClassification());
        validateProfileFields(request);

        Resident resident = resolveOrCreateResident(request, building, classification);

        ResidentProfile profile = new ResidentProfile();
        profile.setResident(resident);
        profile.setBuilding(building);
        profile.setDateOfBirth(request.getDateOfBirth());
        profile.setPermanentAddress(clean(request.getPermanentAddress()));
        profile.setCreatedBy(actor);

        return toProfileResponse(residentProfileRepository.save(profile));
    }

    @Transactional(readOnly = true)
    public List<ResidentProfileResponse> getResidentProfiles(Long buildingId) {
        User actor = directoryAccess.currentActor();
        if (buildingId != null) {
            directoryAccess.requireManagementAccess(actor, buildingId);
            return residentProfileRepository.findByBuildingIdOrderByIdDesc(buildingId).stream()
                    .map(this::toProfileResponse)
                    .toList();
        }
        return buildingRepository.findAll().stream()
                .filter(b -> directoryAccess.canManageBuilding(actor, b))
                .flatMap(b -> residentProfileRepository.findByBuildingIdOrderByIdDesc(b.getId()).stream())
                .map(this::toProfileResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ResidentProfileResponse getResidentProfile(Long profileId) {
        ResidentProfile profile = findProfile(profileId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), profile.getBuilding().getId());
        return toProfileResponse(profile);
    }

    @Transactional
    public ResidentProfileResponse updateResidentProfile(Long profileId, ResidentProfileRequest request) {
        ResidentProfile profile = findProfile(profileId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), profile.getBuilding().getId());

        String classification = normalizeClassification(request.getClassification());
        validateProfileFields(request);

        Resident resident = profile.getResident();
        applyResidentUpdates(resident, request, classification);
        residentRepository.save(resident);

        profile.setDateOfBirth(request.getDateOfBirth());
        profile.setPermanentAddress(clean(request.getPermanentAddress()));
        return toProfileResponse(residentProfileRepository.save(profile));
    }

    // -------------------------------------------------------------------------
    // Tenancy Agreements
    // -------------------------------------------------------------------------

    @Transactional
    public TenancyAgreementResponse createTenancy(TenancyAgreementRequest request) {
        User actor = directoryAccess.currentActor();
        Apartment apartment = apartmentRepository.findById(request.getApartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found with ID: " + request.getApartmentId()));
        ResidentProfile profile = findProfile(request.getResidentProfileId());

        Building building = directoryAccess.requireManagementAccess(actor, apartment.getBuilding().getId());
        if (!profile.getBuilding().getId().equals(building.getId())) {
            throw new IllegalArgumentException("Resident profile and apartment must belong to the same building");
        }
        if (!Boolean.TRUE.equals(apartment.getIsActive())) {
            throw new IllegalArgumentException("Cannot allocate an inactive apartment unit");
        }
        if (tenancyAgreementRepository.existsByApartmentIdAndStatus(apartment.getId(), TenancyStatus.ACTIVE)) {
            throw new DuplicateResourceException("Apartment '" + apartment.getUnitNumber() + "' already has an active tenancy agreement");
        }
        if (apartment.getOccupancyStatus() != OccupancyStatus.VACANT) {
            throw new IllegalArgumentException("Apartment '" + apartment.getUnitNumber() + "' is currently " + apartment.getOccupancyStatus() + ". Vacate it first.");
        }

        String classification = (request.getResidentClassification() != null && !request.getResidentClassification().isBlank())
                ? normalizeClassification(request.getResidentClassification())
                : toClassification(profile.getResident().getResidentType());

        validateTenancyDatesAndTerms(request.getCommencementDate(), request.getExpiryDate(), request.getMonthlyRent(), request.getSecurityDeposit());

        TenancyAgreement agreement = new TenancyAgreement();
        agreement.setBuilding(building);
        agreement.setApartment(apartment);
        agreement.setUnitNumberSnapshot(apartment.getUnitNumber());
        agreement.setResidentProfile(profile);
        agreement.setResidentClassification(classification);
        agreement.setStatus(TenancyStatus.ACTIVE);
        agreement.setCommencementDate(request.getCommencementDate());
        agreement.setExpiryDate(request.getExpiryDate());
        agreement.setMonthlyRent(scaleMoney(request.getMonthlyRent()));
        agreement.setSecurityDeposit(scaleMoney(request.getSecurityDeposit()));
        agreement.setRentalTerms(clean(request.getRentalTerms()));
        if (request.getMoveInInspectionDate() != null) {
            agreement.setMoveInInspectionDate(request.getMoveInInspectionDate());
            agreement.setMoveInInspectionStatus("SCHEDULED");
        }
        agreement.setMoveInInspectionNotes(clean(request.getMoveInInspectionNotes()));
        agreement.setCreatedBy(actor);

        TenancyAgreement saved = tenancyAgreementRepository.save(agreement);

        Resident resident = profile.getResident();
        resident.setResidentType(toResidentType(classification));
        residentRepository.save(resident);

        syncApartmentOccupancy(
                apartment.getId(),
                "OWNER".equals(classification) ? OccupancyStatus.OWNER_OCCUPIED : OccupancyStatus.RENTED,
                resident.getId(),
                saved.getCommencementDate(),
                "Tenancy agreement #" + saved.getId() + " activated (" + classification + ")"
        );

        return toTenancyResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<TenancyAgreementResponse> getTenancies(Long buildingId, Long apartmentId, Long residentProfileId, TenancyStatus status) {
        User actor = directoryAccess.currentActor();
        if (buildingId != null) {
            directoryAccess.requireManagementAccess(actor, buildingId);
        }
        if (apartmentId != null) {
            Apartment apt = apartmentRepository.findById(apartmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Apartment not found with ID: " + apartmentId));
            directoryAccess.requireManagementAccess(actor, apt.getBuilding().getId());
        }
        if (residentProfileId != null) {
            ResidentProfile profile = findProfile(residentProfileId);
            directoryAccess.requireManagementAccess(actor, profile.getBuilding().getId());
        }

        List<TenancyAgreement> source;
        if (buildingId != null && status != null) {
            source = tenancyAgreementRepository.findByBuildingIdAndStatusOrderByCreatedAtDescIdDesc(buildingId, status);
        } else if (buildingId != null) {
            source = tenancyAgreementRepository.findByBuildingIdOrderByCreatedAtDescIdDesc(buildingId);
        } else if (apartmentId != null) {
            source = tenancyAgreementRepository.findByApartmentIdOrderByCreatedAtDescIdDesc(apartmentId);
        } else if (residentProfileId != null) {
            source = tenancyAgreementRepository.findByResidentProfileIdOrderByCreatedAtDescIdDesc(residentProfileId);
        } else {
            source = tenancyAgreementRepository.findAll().stream()
                    .filter(t -> directoryAccess.canManageBuilding(actor, t.getBuilding()))
                    .sorted(Comparator.comparing(TenancyAgreement::getId).reversed())
                    .toList();
        }

        return source.stream()
                .filter(t -> buildingId == null || buildingId.equals(t.getBuilding().getId()))
                .filter(t -> apartmentId == null || (t.getApartment() != null && apartmentId.equals(t.getApartment().getId())))
                .filter(t -> residentProfileId == null || residentProfileId.equals(t.getResidentProfile().getId()))
                .filter(t -> status == null || status == t.getStatus())
                .map(this::toTenancyResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TenancyAgreementResponse getTenancy(Long tenancyId) {
        TenancyAgreement agreement = findTenancy(tenancyId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), agreement.getBuilding().getId());
        return toTenancyResponse(agreement);
    }

    @Transactional
    public TenancyAgreementResponse updateTenancy(Long tenancyId, TenancyAgreementRequest request) {
        TenancyAgreement agreement = findTenancy(tenancyId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), agreement.getBuilding().getId());

        if (agreement.getStatus() == TenancyStatus.ARCHIVED) {
            throw new IllegalArgumentException("Archived tenancy agreements cannot be modified");
        }

        validateTenancyDatesAndTerms(request.getCommencementDate(), request.getExpiryDate(), request.getMonthlyRent(), request.getSecurityDeposit());

        String previousClassification = agreement.getResidentClassification();
        String nextClassification = (request.getResidentClassification() != null && !request.getResidentClassification().isBlank())
                ? normalizeClassification(request.getResidentClassification())
                : previousClassification;

        agreement.setResidentClassification(nextClassification);
        agreement.setCommencementDate(request.getCommencementDate());
        agreement.setExpiryDate(request.getExpiryDate());
        agreement.setMonthlyRent(scaleMoney(request.getMonthlyRent()));
        agreement.setSecurityDeposit(scaleMoney(request.getSecurityDeposit()));
        agreement.setRentalTerms(clean(request.getRentalTerms()));

        if (request.getMoveInInspectionDate() != null) {
            agreement.setMoveInInspectionDate(request.getMoveInInspectionDate());
            if ("PENDING".equals(agreement.getMoveInInspectionStatus())) {
                agreement.setMoveInInspectionStatus("SCHEDULED");
            }
        }
        if (request.getMoveInInspectionNotes() != null) {
            agreement.setMoveInInspectionNotes(clean(request.getMoveInInspectionNotes()));
        }

        TenancyAgreement saved = tenancyAgreementRepository.save(agreement);

        if (!previousClassification.equals(nextClassification)) {
            Resident resident = saved.getResidentProfile().getResident();
            resident.setResidentType(toResidentType(nextClassification));
            residentRepository.save(resident);

            if (saved.getApartment() != null) {
                syncApartmentOccupancy(
                        saved.getApartment().getId(),
                        "OWNER".equals(nextClassification) ? OccupancyStatus.OWNER_OCCUPIED : OccupancyStatus.RENTED,
                        resident.getId(),
                        LocalDate.now(),
                        "Tenancy agreement #" + saved.getId() + " classification updated to " + nextClassification
                );
            }
        }

        return toTenancyResponse(saved);
    }

    @Transactional
    public TenancyAgreementResponse scheduleInspections(Long tenancyId, InspectionScheduleRequest request) {
        TenancyAgreement agreement = findTenancy(tenancyId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), agreement.getBuilding().getId());

        if (agreement.getStatus() == TenancyStatus.ARCHIVED) {
            throw new IllegalArgumentException("Cannot schedule inspections for an archived tenancy");
        }

        LocalDate nextMoveInDate = request.getMoveInInspectionDate() != null
                ? request.getMoveInInspectionDate()
                : agreement.getMoveInInspectionDate();
        LocalDate nextMoveOutDate = request.getMoveOutInspectionDate() != null
                ? request.getMoveOutInspectionDate()
                : agreement.getMoveOutInspectionDate();

        if (nextMoveInDate != null && nextMoveOutDate != null && nextMoveOutDate.isBefore(nextMoveInDate)) {
            throw new IllegalArgumentException("Move-out inspection date cannot be earlier than move-in inspection date");
        }

        if (request.getMoveInInspectionDate() != null) {
            agreement.setMoveInInspectionDate(request.getMoveInInspectionDate());
            if (request.getMoveInInspectionStatus() == null && "PENDING".equals(agreement.getMoveInInspectionStatus())) {
                agreement.setMoveInInspectionStatus("SCHEDULED");
            }
        }
        if (request.getMoveInInspectionStatus() != null && !request.getMoveInInspectionStatus().isBlank()) {
            agreement.setMoveInInspectionStatus(normalizeInspectionStatus(request.getMoveInInspectionStatus()));
        }
        if (request.getMoveInInspectionNotes() != null) {
            agreement.setMoveInInspectionNotes(clean(request.getMoveInInspectionNotes()));
        }

        if (request.getMoveOutInspectionDate() != null) {
            agreement.setMoveOutInspectionDate(request.getMoveOutInspectionDate());
            if (request.getMoveOutInspectionStatus() == null && "PENDING".equals(agreement.getMoveOutInspectionStatus())) {
                agreement.setMoveOutInspectionStatus("SCHEDULED");
            }
        }
        if (request.getMoveOutInspectionStatus() != null && !request.getMoveOutInspectionStatus().isBlank()) {
            agreement.setMoveOutInspectionStatus(normalizeInspectionStatus(request.getMoveOutInspectionStatus()));
        }
        if (request.getMoveOutInspectionNotes() != null) {
            agreement.setMoveOutInspectionNotes(clean(request.getMoveOutInspectionNotes()));
        }

        return toTenancyResponse(tenancyAgreementRepository.save(agreement));
    }

    @Transactional
    public TenancyAgreementResponse terminateTenancy(Long tenancyId, TenancyTerminationRequest request) {
        TenancyAgreement agreement = findTenancy(tenancyId);
        directoryAccess.requireManagementAccess(directoryAccess.currentActor(), agreement.getBuilding().getId());

        if (agreement.getStatus() == TenancyStatus.ARCHIVED) {
            throw new IllegalArgumentException("Tenancy agreement is already terminated and archived");
        }

        LocalDate termDate = request.getTerminationDate() != null ? request.getTerminationDate() : LocalDate.now();
        if (termDate.isBefore(agreement.getCommencementDate())) {
            throw new IllegalArgumentException("Termination date cannot be earlier than commencement date");
        }
        String reason = clean(request.getTerminationReason());
        if (reason == null) {
            throw new IllegalArgumentException("Termination reason is required");
        }

        if (request.getMoveOutInspectionDate() != null) {
            if (agreement.getMoveInInspectionDate() != null && request.getMoveOutInspectionDate().isBefore(agreement.getMoveInInspectionDate())) {
                throw new IllegalArgumentException("Move-out inspection date cannot be earlier than move-in inspection date");
            }
            agreement.setMoveOutInspectionDate(request.getMoveOutInspectionDate());
            if (request.getMoveOutInspectionStatus() == null && "PENDING".equals(agreement.getMoveOutInspectionStatus())) {
                agreement.setMoveOutInspectionStatus("SCHEDULED");
            }
        }
        if (request.getMoveOutInspectionStatus() != null && !request.getMoveOutInspectionStatus().isBlank()) {
            agreement.setMoveOutInspectionStatus(normalizeInspectionStatus(request.getMoveOutInspectionStatus()));
        }
        if (request.getMoveOutInspectionNotes() != null) {
            agreement.setMoveOutInspectionNotes(clean(request.getMoveOutInspectionNotes()));
        }

        agreement.setStatus(TenancyStatus.ARCHIVED);
        agreement.setTerminationDate(termDate);
        agreement.setTerminationReason(reason);
        agreement.setArchivedAt(Instant.now());

        TenancyAgreement saved = tenancyAgreementRepository.save(agreement);

        if (saved.getApartment() != null) {
            syncApartmentOccupancy(
                    saved.getApartment().getId(),
                    OccupancyStatus.VACANT,
                    null,
                    termDate,
                    "Tenancy agreement #" + saved.getId() + " terminated and archived: " + reason
            );
        }

        return toTenancyResponse(saved);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ResidentProfile findProfile(Long id) {
        return residentProfileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Resident profile not found with ID: " + id));
    }

    private TenancyAgreement findTenancy(Long id) {
        return tenancyAgreementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tenancy agreement not found with ID: " + id));
    }

    private Resident resolveOrCreateResident(ResidentProfileRequest request, Building building, String classification) {
        String email = request.getEmail().trim();

        Optional<User> existingUserOpt = Optional.empty();
        if (request.getResidentId() != null) {
            existingUserOpt = Optional.of(userRepository.findById(request.getResidentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Resident user not found with ID: " + request.getResidentId())));
        } else {
            existingUserOpt = userRepository.findByEmail(email);
        }

        if (existingUserOpt.isPresent()) {
            Resident resident = requireResidentRole(existingUserOpt.get());
            if (residentProfileRepository.existsByResidentIdAndBuildingId(resident.getId(), building.getId())) {
                throw new DuplicateResourceException("A resident profile for this resident already exists in building '" + building.getName() + "'");
            }
            applyResidentUpdates(resident, request, classification);
            return residentRepository.save(resident);
        }

        Resident resident = new Resident();
        resident.setEmail(email);
        resident.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        resident.setRole("RESIDENT");
        resident.setIsActive(true);
        resident.setSharePhone(false);
        resident.setShareEmail(false);
        resident.setShareEmergencyContacts(false);
        applyResidentFields(resident, request, classification);
        return residentRepository.save(resident);
    }

    private Resident requireResidentRole(User user) {
        if (!"RESIDENT".equalsIgnoreCase(user.getRole())) {
            throw new IllegalArgumentException("Only RESIDENT accounts can be registered in residency profiles");
        }
        return residentRepository.findById(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident record not found for user ID: " + user.getId()));
    }

    private void applyResidentUpdates(Resident resident, ResidentProfileRequest request, String classification) {
        String email = request.getEmail().trim();
        userRepository.findByEmail(email)
                .filter(other -> !Objects.equals(other.getId(), resident.getId()))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("Email already in use: " + email);
                });
        resident.setEmail(email);
        applyResidentFields(resident, request, classification);
    }

    private void applyResidentFields(Resident resident, ResidentProfileRequest request, String classification) {
        resident.setName(request.getName().trim());
        resident.setPhoneNumber(request.getPhoneNumber().trim());
        resident.setResidentType(toResidentType(classification));
        resident.setNidPassportNumber(clean(request.getNidPassportNumber()));
        resident.setOccupation(clean(request.getOccupation()));

        EmergencyContact ec = request.getEmergencyContact();
        if (ec != null) {
            resident.setEmergencyContactName(clean(ec.getName()));
            resident.setEmergencyContactRelationship(clean(ec.getRelationship()));
            resident.setEmergencyContactPhone(clean(ec.getPhone()));
        } else {
            resident.setEmergencyContactName(null);
            resident.setEmergencyContactRelationship(null);
            resident.setEmergencyContactPhone(null);
        }
    }

    private void validateProfileFields(ResidentProfileRequest request) {
        if (request.getDateOfBirth() != null && request.getDateOfBirth().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date of birth cannot be in the future");
        }
        EmergencyContact ec = request.getEmergencyContact();
        if (ec != null) {
            String ecName = clean(ec.getName());
            String ecRel = clean(ec.getRelationship());
            String ecPhone = clean(ec.getPhone());
            if ((ecName == null) != (ecPhone == null)) {
                throw new IllegalArgumentException("Supply both emergency contact name and phone number");
            }
            if (ecRel != null && ecName == null) {
                throw new IllegalArgumentException("Emergency contact name is required when relationship is provided");
            }
        }
    }

    private void validateTenancyDatesAndTerms(LocalDate commencement, LocalDate expiry, BigDecimal rent, BigDecimal deposit) {
        if (commencement == null) {
            throw new IllegalArgumentException("Commencement date is required");
        }
        if (expiry != null && expiry.isBefore(commencement)) {
            throw new IllegalArgumentException("Expiry date cannot be earlier than commencement date");
        }
        if (rent != null && rent.signum() < 0) {
            throw new IllegalArgumentException("Monthly rent must be zero or greater");
        }
        if (deposit != null && deposit.signum() < 0) {
            throw new IllegalArgumentException("Security deposit must be zero or greater");
        }
    }

    private void syncApartmentOccupancy(Long apartmentId, OccupancyStatus status, Long residentId, LocalDate effectiveDate, String notes) {
        OccupancyUpdateRequest req = new OccupancyUpdateRequest();
        req.setNewStatus(status);
        req.setNewResidentId(residentId);
        req.setEffectiveDate(effectiveDate);
        req.setNotes(notes);
        apartmentService.updateOccupancyStatus(apartmentId, req);
    }

    private String normalizeClassification(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Resident classification is required (OWNER or TENANT)");
        }
        String normalized = value.trim().toUpperCase();
        if ("OWNER".equals(normalized) || "OWNER_RESIDENT".equals(normalized)) {
            return "OWNER";
        }
        if ("TENANT".equals(normalized)) {
            return "TENANT";
        }
        throw new IllegalArgumentException("Resident classification must be OWNER or TENANT");
    }

    private String toResidentType(String classification) {
        return "OWNER".equals(classification) ? "OWNER_RESIDENT" : "TENANT";
    }

    private String toClassification(String residentType) {
        return "OWNER_RESIDENT".equalsIgnoreCase(residentType) ? "OWNER" : "TENANT";
    }

    private String normalizeInspectionStatus(String status) {
        String normalized = status.trim().toUpperCase();
        if (!VALID_INSPECTION_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException("Inspection status must be PENDING, SCHEDULED, or COMPLETED");
        }
        return normalized;
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String clean(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private ResidentProfileResponse toProfileResponse(ResidentProfile profile) {
        Resident resident = profile.getResident();
        ResidentProfileResponse dto = new ResidentProfileResponse();
        dto.setId(profile.getId());
        dto.setResidentId(resident.getId());
        dto.setBuildingId(profile.getBuilding().getId());
        dto.setBuildingName(profile.getBuilding().getName());
        dto.setName(resident.getName());
        dto.setEmail(resident.getEmail());
        dto.setPhoneNumber(resident.getPhoneNumber());
        dto.setClassification(toClassification(resident.getResidentType()));
        dto.setResidentType(resident.getResidentType());
        dto.setNidPassportNumber(resident.getNidPassportNumber());
        dto.setOccupation(resident.getOccupation());
        dto.setDateOfBirth(profile.getDateOfBirth());
        dto.setPermanentAddress(profile.getPermanentAddress());
        dto.setEmergencyContact(new EmergencyContact(
                resident.getEmergencyContactName(),
                resident.getEmergencyContactRelationship(),
                resident.getEmergencyContactPhone()
        ));

        tenancyAgreementRepository.findByResidentProfileIdOrderByCreatedAtDescIdDesc(profile.getId()).stream()
                .filter(t -> t.getStatus() == TenancyStatus.ACTIVE)
                .findFirst()
                .ifPresent(active -> {
                    dto.setActiveTenancyId(active.getId());
                    dto.setActiveUnitNumber(active.getUnitNumberSnapshot());
                });

        dto.setIsActive(resident.getIsActive());
        dto.setCreatedAt(profile.getCreatedAt());
        dto.setUpdatedAt(profile.getUpdatedAt());
        return dto;
    }

    private TenancyAgreementResponse toTenancyResponse(TenancyAgreement agreement) {
        ResidentProfile profile = agreement.getResidentProfile();
        Resident resident = profile.getResident();
        Apartment apt = agreement.getApartment();

        TenancyAgreementResponse dto = new TenancyAgreementResponse();
        dto.setId(agreement.getId());
        dto.setBuildingId(agreement.getBuilding().getId());
        dto.setBuildingName(agreement.getBuilding().getName());
        dto.setApartmentId(apt != null ? apt.getId() : null);
        dto.setUnitNumber(agreement.getUnitNumberSnapshot());
        if (apt != null && apt.getFloor() != null) {
            dto.setFloorNumber(apt.getFloor().getFloorNumber());
            dto.setBlockWing(apt.getFloor().getBlockWing());
        }
        dto.setResidentProfileId(profile.getId());
        dto.setResidentId(resident.getId());
        dto.setResidentName(resident.getName());
        dto.setResidentEmail(resident.getEmail());
        dto.setResidentPhone(resident.getPhoneNumber());
        dto.setResidentClassification(agreement.getResidentClassification());
        dto.setStatus(agreement.getStatus());
        dto.setCommencementDate(agreement.getCommencementDate());
        dto.setExpiryDate(agreement.getExpiryDate());
        dto.setMonthlyRent(agreement.getMonthlyRent());
        dto.setSecurityDeposit(agreement.getSecurityDeposit());
        dto.setRentalTerms(agreement.getRentalTerms());
        dto.setMoveInInspectionDate(agreement.getMoveInInspectionDate());
        dto.setMoveInInspectionStatus(agreement.getMoveInInspectionStatus());
        dto.setMoveInInspectionNotes(agreement.getMoveInInspectionNotes());
        dto.setMoveOutInspectionDate(agreement.getMoveOutInspectionDate());
        dto.setMoveOutInspectionStatus(agreement.getMoveOutInspectionStatus());
        dto.setMoveOutInspectionNotes(agreement.getMoveOutInspectionNotes());
        dto.setTerminationDate(agreement.getTerminationDate());
        dto.setTerminationReason(agreement.getTerminationReason());
        dto.setArchivedAt(agreement.getArchivedAt());
        dto.setCreatedAt(agreement.getCreatedAt());
        dto.setUpdatedAt(agreement.getUpdatedAt());
        return dto;
    }
}
