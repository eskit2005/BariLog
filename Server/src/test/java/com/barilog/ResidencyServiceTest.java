package com.barilog;

import com.barilog.dtos.request.*;
import com.barilog.dtos.response.ResidentProfileResponse;
import com.barilog.dtos.response.TenancyAgreementResponse;
import com.barilog.entities.*;
import com.barilog.exceptions.DuplicateResourceException;
import com.barilog.repositories.*;
import com.barilog.services.ApartmentService;
import com.barilog.services.DirectoryAccessService;
import com.barilog.services.ResidencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResidencyServiceTest {

    @Mock private ResidentProfileRepository residentProfileRepository;
    @Mock private TenancyAgreementRepository tenancyAgreementRepository;
    @Mock private ResidentRepository residentRepository;
    @Mock private UserRepository userRepository;
    @Mock private BuildingRepository buildingRepository;
    @Mock private ApartmentRepository apartmentRepository;
    @Mock private ApartmentService apartmentService;
    @Mock private DirectoryAccessService directoryAccess;
    @Mock private PasswordEncoder passwordEncoder;

    private ResidencyService residencyService;

    private Manager manager;
    private Building buildingA;
    private Building buildingB;
    private Floor floor1;
    private Apartment apartment1A;
    private Resident residentUser;
    private ResidentProfile profileA;

    @BeforeEach
    void setUp() {
        residencyService = new ResidencyService(
                residentProfileRepository,
                tenancyAgreementRepository,
                residentRepository,
                userRepository,
                buildingRepository,
                apartmentRepository,
                apartmentService,
                directoryAccess,
                passwordEncoder
        );

        manager = new Manager();
        manager.setId(1L);
        manager.setName("Manager A");
        manager.setEmail("manager@barilog.test");
        manager.setRole("MANAGER");
        manager.setIsActive(true);

        buildingA = new Building();
        buildingA.setId(10L);
        buildingA.setName("Tower A");
        buildingA.setManager(manager);

        buildingB = new Building();
        buildingB.setId(20L);
        buildingB.setName("Tower B");

        floor1 = new Floor();
        floor1.setId(100L);
        floor1.setBuilding(buildingA);
        floor1.setFloorNumber(1);
        floor1.setBlockWing("Main");

        apartment1A = new Apartment();
        apartment1A.setId(200L);
        apartment1A.setBuilding(buildingA);
        apartment1A.setFloor(floor1);
        apartment1A.setUnitNumber("1A");
        apartment1A.setOccupancyStatus(OccupancyStatus.VACANT);
        apartment1A.setIsActive(true);

        residentUser = new Resident();
        residentUser.setId(50L);
        residentUser.setName("Alice Tenant");
        residentUser.setEmail("alice@example.test");
        residentUser.setPhoneNumber("+8801711111111");
        residentUser.setRole("RESIDENT");
        residentUser.setResidentType("TENANT");
        residentUser.setIsActive(true);

        profileA = new ResidentProfile();
        profileA.setId(300L);
        profileA.setResident(residentUser);
        profileA.setBuilding(buildingA);
        profileA.setPermanentAddress("Dhaka");

        lenient().when(directoryAccess.currentActor()).thenReturn(manager);
        lenient().when(directoryAccess.requireManagementAccess(manager, 10L)).thenReturn(buildingA);
    }

    @Test
    void createAndUpdateResidentProfile_ReusesResidentFieldsWithoutDuplication() {
        when(userRepository.findByEmail("alice@example.test")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(residentRepository.save(any(Resident.class))).thenAnswer(inv -> {
            Resident r = inv.getArgument(0);
            r.setId(50L);
            return r;
        });
        when(residentProfileRepository.save(any(ResidentProfile.class))).thenAnswer(inv -> {
            ResidentProfile p = inv.getArgument(0);
            p.setId(300L);
            return p;
        });
        when(tenancyAgreementRepository.findByResidentProfileIdOrderByCreatedAtDescIdDesc(300L)).thenReturn(List.of());

        ResidentProfileRequest createReq = new ResidentProfileRequest();
        createReq.setBuildingId(10L);
        createReq.setName("Alice Tenant");
        createReq.setEmail("alice@example.test");
        createReq.setPhoneNumber("+8801711111111");
        createReq.setClassification("TENANT");
        createReq.setNidPassportNumber("NID-12345");
        createReq.setOccupation("Engineer");
        createReq.setDateOfBirth(LocalDate.of(1995, 5, 10));
        createReq.setPermanentAddress("Banani, Dhaka");
        createReq.setEmergencyContact(new EmergencyContact("Bob", "Brother", "+8801722222222"));

        ResidentProfileResponse created = residencyService.createResidentProfile(createReq);

        assertEquals(300L, created.getId());
        assertEquals(50L, created.getResidentId());
        assertEquals("TENANT", created.getClassification());
        assertEquals("NID-12345", created.getNidPassportNumber());
        assertEquals("Bob", created.getEmergencyContact().getName());

        when(residentProfileRepository.findById(300L)).thenReturn(Optional.of(profileA));
        when(userRepository.findByEmail("alice@example.test")).thenReturn(Optional.of(residentUser));

        ResidentProfileRequest updateReq = new ResidentProfileRequest();
        updateReq.setName("Alice Updated");
        updateReq.setEmail("alice@example.test");
        updateReq.setPhoneNumber("+8801799999999");
        updateReq.setClassification("OWNER");
        updateReq.setOccupation("Architect");
        updateReq.setPermanentAddress("Gulshan, Dhaka");
        updateReq.setEmergencyContact(new EmergencyContact("Carol", "Mother", "+8801733333333"));

        ResidentProfileResponse updated = residencyService.updateResidentProfile(300L, updateReq);
        assertEquals("Alice Updated", updated.getName());
        assertEquals("OWNER", updated.getClassification());
        assertEquals("OWNER_RESIDENT", updated.getResidentType());
        assertEquals("Gulshan, Dhaka", updated.getPermanentAddress());
        assertEquals("Carol", updated.getEmergencyContact().getName());
    }

    @Test
    void createResidentProfile_RejectsManagerRoleAndDuplicateBuildingProfile() {
        Manager otherManager = new Manager();
        otherManager.setId(2L);
        otherManager.setRole("MANAGER");
        when(userRepository.findByEmail("mgr@example.test")).thenReturn(Optional.of(otherManager));

        ResidentProfileRequest req = new ResidentProfileRequest();
        req.setBuildingId(10L);
        req.setName("Bad Manager");
        req.setEmail("mgr@example.test");
        req.setPhoneNumber("+8801700000000");
        req.setClassification("TENANT");

        assertThrows(IllegalArgumentException.class, () -> residencyService.createResidentProfile(req));

        when(userRepository.findByEmail("alice@example.test")).thenReturn(Optional.of(residentUser));
        when(residentRepository.findById(50L)).thenReturn(Optional.of(residentUser));
        when(residentProfileRepository.existsByResidentIdAndBuildingId(50L, 10L)).thenReturn(true);

        req.setEmail("alice@example.test");
        assertThrows(DuplicateResourceException.class, () -> residencyService.createResidentProfile(req));
    }

    @Test
    void createTenancy_SyncsApartmentOccupancyForTenantAndOwner() {
        when(apartmentRepository.findById(200L)).thenReturn(Optional.of(apartment1A));
        when(residentProfileRepository.findById(300L)).thenReturn(Optional.of(profileA));
        when(tenancyAgreementRepository.existsByApartmentIdAndStatus(200L, TenancyStatus.ACTIVE)).thenReturn(false);
        when(tenancyAgreementRepository.save(any(TenancyAgreement.class))).thenAnswer(inv -> {
            TenancyAgreement t = inv.getArgument(0);
            t.setId(400L);
            return t;
        });

        TenancyAgreementRequest req = new TenancyAgreementRequest();
        req.setApartmentId(200L);
        req.setResidentProfileId(300L);
        req.setResidentClassification("TENANT");
        req.setCommencementDate(LocalDate.of(2026, 1, 1));
        req.setExpiryDate(LocalDate.of(2026, 12, 31));
        req.setMonthlyRent(new BigDecimal("35000"));
        req.setSecurityDeposit(new BigDecimal("70000"));
        req.setRentalTerms("12-month fixed lease");
        req.setMoveInInspectionDate(LocalDate.of(2026, 1, 1));

        TenancyAgreementResponse res = residencyService.createTenancy(req);

        assertEquals(TenancyStatus.ACTIVE, res.getStatus());
        assertEquals("TENANT", res.getResidentClassification());
        assertEquals("SCHEDULED", res.getMoveInInspectionStatus());

        ArgumentCaptor<OccupancyUpdateRequest> captor = ArgumentCaptor.forClass(OccupancyUpdateRequest.class);
        verify(apartmentService).updateOccupancyStatus(eq(200L), captor.capture());
        assertEquals(OccupancyStatus.RENTED, captor.getValue().getNewStatus());
        assertEquals(50L, captor.getValue().getNewResidentId());

        // Verify OWNER classification syncs to OWNER_OCCUPIED
        req.setResidentClassification("OWNER");
        req.setExpiryDate(null);
        residencyService.createTenancy(req);
        verify(apartmentService, times(2)).updateOccupancyStatus(eq(200L), captor.capture());
        assertEquals(OccupancyStatus.OWNER_OCCUPIED, captor.getValue().getNewStatus());
    }

    @Test
    void createTenancy_RejectsInvalidDatesAmountsCrossBuildingAndDuplicateActive() {
        when(apartmentRepository.findById(200L)).thenReturn(Optional.of(apartment1A));
        when(residentProfileRepository.findById(300L)).thenReturn(Optional.of(profileA));
        when(tenancyAgreementRepository.existsByApartmentIdAndStatus(200L, TenancyStatus.ACTIVE)).thenReturn(false);

        TenancyAgreementRequest badDates = new TenancyAgreementRequest();
        badDates.setApartmentId(200L);
        badDates.setResidentProfileId(300L);
        badDates.setCommencementDate(LocalDate.of(2026, 6, 1));
        badDates.setExpiryDate(LocalDate.of(2026, 5, 1));
        assertThrows(IllegalArgumentException.class, () -> residencyService.createTenancy(badDates));

        badDates.setExpiryDate(LocalDate.of(2026, 12, 1));
        badDates.setMonthlyRent(new BigDecimal("-100"));
        assertThrows(IllegalArgumentException.class, () -> residencyService.createTenancy(badDates));

        badDates.setMonthlyRent(new BigDecimal("1000"));
        badDates.setSecurityDeposit(new BigDecimal("-1"));
        assertThrows(IllegalArgumentException.class, () -> residencyService.createTenancy(badDates));

        // Cross-building mismatch
        profileA.setBuilding(buildingB);
        assertThrows(IllegalArgumentException.class, () -> residencyService.createTenancy(badDates));
        profileA.setBuilding(buildingA);

        // Duplicate active tenancy
        when(tenancyAgreementRepository.existsByApartmentIdAndStatus(200L, TenancyStatus.ACTIVE)).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> residencyService.createTenancy(badDates));
    }

    @Test
    void scheduleInspectionsAndTerminateTenancy_ArchivesAndVacatesUnit() {
        TenancyAgreement active = new TenancyAgreement();
        active.setId(400L);
        active.setBuilding(buildingA);
        active.setApartment(apartment1A);
        active.setUnitNumberSnapshot("1A");
        active.setResidentProfile(profileA);
        active.setResidentClassification("TENANT");
        active.setStatus(TenancyStatus.ACTIVE);
        active.setCommencementDate(LocalDate.of(2026, 1, 1));

        when(tenancyAgreementRepository.findById(400L)).thenReturn(Optional.of(active));
        when(tenancyAgreementRepository.save(any(TenancyAgreement.class))).thenAnswer(inv -> inv.getArgument(0));

        // Reject move-out before move-in
        InspectionScheduleRequest badInsp = new InspectionScheduleRequest();
        badInsp.setMoveInInspectionDate(LocalDate.of(2026, 2, 10));
        badInsp.setMoveOutInspectionDate(LocalDate.of(2026, 2, 5));
        assertThrows(IllegalArgumentException.class, () -> residencyService.scheduleInspections(400L, badInsp));

        InspectionScheduleRequest validInsp = new InspectionScheduleRequest();
        validInsp.setMoveInInspectionDate(LocalDate.of(2026, 1, 2));
        validInsp.setMoveInInspectionStatus("COMPLETED");
        validInsp.setMoveOutInspectionDate(LocalDate.of(2026, 12, 30));
        validInsp.setMoveOutInspectionNotes("Check walls and meter");

        TenancyAgreementResponse scheduled = residencyService.scheduleInspections(400L, validInsp);
        assertEquals("COMPLETED", scheduled.getMoveInInspectionStatus());
        assertEquals("SCHEDULED", scheduled.getMoveOutInspectionStatus());

        // Reject termination before commencement
        TenancyTerminationRequest badTerm = new TenancyTerminationRequest();
        badTerm.setTerminationDate(LocalDate.of(2025, 12, 1));
        badTerm.setTerminationReason("Early exit");
        assertThrows(IllegalArgumentException.class, () -> residencyService.terminateTenancy(400L, badTerm));

        TenancyTerminationRequest termReq = new TenancyTerminationRequest();
        termReq.setTerminationDate(LocalDate.of(2026, 12, 31));
        termReq.setTerminationReason("Lease completed");
        termReq.setMoveOutInspectionStatus("COMPLETED");

        TenancyAgreementResponse archived = residencyService.terminateTenancy(400L, termReq);
        assertEquals(TenancyStatus.ARCHIVED, archived.getStatus());
        assertNotNull(archived.getArchivedAt());
        assertEquals("Lease completed", archived.getTerminationReason());
        assertEquals("COMPLETED", archived.getMoveOutInspectionStatus());

        ArgumentCaptor<OccupancyUpdateRequest> captor = ArgumentCaptor.forClass(OccupancyUpdateRequest.class);
        verify(apartmentService).updateOccupancyStatus(eq(200L), captor.capture());
        assertEquals(OccupancyStatus.VACANT, captor.getValue().getNewStatus());
        assertNull(captor.getValue().getNewResidentId());

        // Archived tenancy cannot be mutated or terminated again
        assertThrows(IllegalArgumentException.class, () -> residencyService.scheduleInspections(400L, validInsp));
        assertThrows(IllegalArgumentException.class, () -> residencyService.terminateTenancy(400L, termReq));
    }

    @Test
    void outsiderManagerAccessDenied() {
        when(directoryAccess.requireManagementAccess(manager, 20L)).thenThrow(new AccessDeniedException("Denied"));
        ResidentProfileRequest req = new ResidentProfileRequest();
        req.setBuildingId(20L);
        req.setName("Outsider");
        req.setEmail("out@example.test");
        req.setPhoneNumber("+8801700000001");
        req.setClassification("TENANT");

        assertThrows(AccessDeniedException.class, () -> residencyService.createResidentProfile(req));
    }
}
