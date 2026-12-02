package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ResidentControllerApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-r2-test-", ".db");
            database.toFile().deleteOnExit();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database + "?foreign_keys=on");
        registry.add("spring.jwt.secret", () -> "dGVzdFNlY3JldEtleUZvckJhcmlMb2dVbml0VGVzdHMyNTZiaXRzIQ==");
    }

    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired BuildingRepository buildings;
    @Autowired FloorRepository floors;
    @Autowired ApartmentRepository apartments;
    @Autowired JwtService jwt;

    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name, String emailPrefix) {
        u.setName(name);
        u.setEmail(emailPrefix + "@example.test");
        u.setPassword("unused-test-hash");
        u.setRole(u instanceof Manager ? "MANAGER"
                : u instanceof Staff ? "STAFF"
                : u instanceof SecurityStaff ? "SECURITY"
                : u instanceof Admin ? "ADMIN"
                : "RESIDENT");
        u.setPhoneNumber("+8801700112233");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("Road 12, Banani");
        b.setTotalFloors(4);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private Apartment vacantUnit(Building b, String unitNumber) {
        Floor f = new Floor();
        f.setBuilding(b);
        f.setFloorNumber(1);
        f.setBlockWing("Wing-" + unitNumber);
        f = floors.saveAndFlush(f);

        Apartment a = new Apartment();
        a.setBuilding(b);
        a.setFloor(f);
        a.setUnitNumber(unitNumber);
        a.setSizeSqft(new BigDecimal("1200.00"));
        a.setBhkType("3 BHK");
        a.setOccupancyStatus(OccupancyStatus.VACANT);
        a.setIsActive(true);
        return apartments.saveAndFlush(a);
    }

    private String bearer(User u) {
        return "Bearer " + jwt.getAccessToken(u);
    }

    @Test
    void fullR2LifecycleAuthorizationIsolationAndR1Sync() throws Exception {
        Manager managerA = account(new Manager(), "Manager A", "mgr_a_" + System.nanoTime());
        Manager managerB = account(new Manager(), "Manager B", "mgr_b_" + System.nanoTime());
        Resident resident = account(new Resident(), "Existing Resident", "res_" + System.nanoTime());
        Staff staff = account(new Staff(), "Tech", "staff_" + System.nanoTime());

        Building buildingA = building("Green Valley " + System.nanoTime(), managerA);
        Building buildingB = building("Lake View " + System.nanoTime(), managerB);
        Apartment unit1A = vacantUnit(buildingA, "1A");

        // 1. Unauthenticated & non-manager access checks
        mvc.perform(get("/api/residents").param("buildingId", buildingA.getId().toString()))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/residents").param("buildingId", buildingA.getId().toString())
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/tenancies").param("buildingId", buildingA.getId().toString())
                        .header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // 2. Register a new resident in Building A (pre-tenancy building binding)
        String residentEmail = "tenant.new." + System.nanoTime() + "@example.test";
        MvcResult createProfileResult = mvc.perform(post("/api/residents")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "buildingId": %d,
                                  "name": "Tariq Hasan",
                                  "email": "%s",
                                  "phoneNumber": "+8801712345678",
                                  "classification": "TENANT",
                                  "nidPassportNumber": "NID-998877",
                                  "occupation": "Doctor",
                                  "dateOfBirth": "1992-03-14",
                                  "permanentAddress": "Chittagong",
                                  "emergencyContact": {
                                    "name": "Nadia Hasan",
                                    "relationship": "Spouse",
                                    "phone": "+8801812345678"
                                  }
                                }
                                """.formatted(buildingA.getId(), residentEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tariq Hasan"))
                .andExpect(jsonPath("$.classification").value("TENANT"))
                .andExpect(jsonPath("$.nidPassportNumber").value("NID-998877"))
                .andExpect(jsonPath("$.emergencyContact.name").value("Nadia Hasan"))
                .andReturn();

        long profileId = ((Number) JsonPath.read(createProfileResult.getResponse().getContentAsString(), "$.id")).longValue();

        // Manager B cannot access or modify Building A's unassigned resident profile
        mvc.perform(get("/api/residents/" + profileId).header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/residents").param("buildingId", buildingA.getId().toString())
                        .header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        // 3. Invalid dates & negative rent checks
        mvc.perform(post("/api/tenancies")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "apartmentId": %d,
                                  "residentProfileId": %d,
                                  "residentClassification": "TENANT",
                                  "commencementDate": "2026-06-01",
                                  "expiryDate": "2026-05-01",
                                  "monthlyRent": 30000
                                }
                                """.formatted(unit1A.getId(), profileId)))
                .andExpect(status().isBadRequest());

        // 4. Create ACTIVE tenancy and verify R1 Apartment occupancy synchronization
        MvcResult tenancyResult = mvc.perform(post("/api/tenancies")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "apartmentId": %d,
                                  "residentProfileId": %d,
                                  "residentClassification": "TENANT",
                                  "commencementDate": "2026-01-01",
                                  "expiryDate": "2026-12-31",
                                  "monthlyRent": 32000,
                                  "securityDeposit": 64000,
                                  "rentalTerms": "Rent due on the 5th of each month.",
                                  "moveInInspectionDate": "2026-01-01",
                                  "moveInInspectionNotes": "Keys handed over"
                                }
                                """.formatted(unit1A.getId(), profileId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.unitNumber").value("1A"))
                .andExpect(jsonPath("$.moveInInspectionStatus").value("SCHEDULED"))
                .andReturn();

        long tenancyId = ((Number) JsonPath.read(tenancyResult.getResponse().getContentAsString(), "$.id")).longValue();

        // Duplicate active tenancy on same apartment must fail (409 Conflict)
        mvc.perform(post("/api/tenancies")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "apartmentId": %d,
                                  "residentProfileId": %d,
                                  "commencementDate": "2026-02-01",
                                  "expiryDate": "2026-12-31"
                                }
                                """.formatted(unit1A.getId(), profileId)))
                .andExpect(status().isConflict());

        // R1 Apartment endpoint reflects RENTED & currentResident
        mvc.perform(get("/api/apartments/" + unit1A.getId())
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancyStatus").value("RENTED"))
                .andExpect(jsonPath("$.currentResidentName").value("Tariq Hasan"));

        // Manager B cannot access Building A's tenancy
        mvc.perform(get("/api/tenancies/" + tenancyId).header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        // 5. Schedule move-out inspection
        mvc.perform(patch("/api/tenancies/" + tenancyId + "/inspections")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "moveInInspectionStatus": "COMPLETED",
                                  "moveOutInspectionDate": "2026-12-30",
                                  "moveOutInspectionNotes": "Final walkthrough scheduled"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moveInInspectionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.moveOutInspectionStatus").value("SCHEDULED"));

        // 6. Terminate and archive tenancy -> R1 reverts to VACANT
        mvc.perform(post("/api/tenancies/" + tenancyId + "/terminate")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "terminationDate": "2026-12-31",
                                  "terminationReason": "Lease expired and tenant vacated",
                                  "moveOutInspectionStatus": "COMPLETED"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.terminationDate").value("2026-12-31"))
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        // R1 Apartment endpoint reflects VACANT and history contains both transitions
        mvc.perform(get("/api/apartments/" + unit1A.getId())
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancyStatus").value("VACANT"))
                .andExpect(jsonPath("$.currentResidentId").isEmpty());

        mvc.perform(get("/api/apartments/" + unit1A.getId() + "/history")
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Archived tenancy remains queryable & immutable
        mvc.perform(get("/api/tenancies")
                        .param("buildingId", buildingA.getId().toString())
                        .param("status", "ARCHIVED")
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].unitNumber").value("1A"));

        mvc.perform(post("/api/tenancies/" + tenancyId + "/terminate")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"terminationReason\":\"Duplicate\"}"))
                .andExpect(status().isBadRequest());

        // 7. Re-allocate unit to an OWNER profile after archival (proves partial unique index allows new ACTIVE after ARCHIVED)
        MvcResult ownerProfileRes = mvc.perform(post("/api/residents")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "buildingId": %d,
                                  "residentId": %d,
                                  "name": "Existing Resident Owner",
                                  "email": "%s",
                                  "phoneNumber": "+8801700112233",
                                  "classification": "OWNER"
                                }
                                """.formatted(buildingA.getId(), resident.getId(), resident.getEmail())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classification").value("OWNER"))
                .andReturn();

        long ownerProfileId = ((Number) JsonPath.read(ownerProfileRes.getResponse().getContentAsString(), "$.id")).longValue();

        mvc.perform(post("/api/tenancies")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("""
                                {
                                  "apartmentId": %d,
                                  "residentProfileId": %d,
                                  "residentClassification": "OWNER",
                                  "commencementDate": "2027-01-01"
                                }
                                """.formatted(unit1A.getId(), ownerProfileId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.residentClassification").value("OWNER"));

        mvc.perform(get("/api/apartments/" + unit1A.getId())
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancyStatus").value("OWNER_OCCUPIED"));

        // Building B remains completely empty for Manager B
        mvc.perform(get("/api/tenancies").param("buildingId", buildingB.getId().toString())
                        .header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // SQLite FK integrity check
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + database + "?foreign_keys=on");
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("PRAGMA foreign_key_check")) {
            assertFalse(rs.next());
        }
    }
}
