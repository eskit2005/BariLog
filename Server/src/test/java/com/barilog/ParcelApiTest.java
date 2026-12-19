package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ParcelApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-parcel-test-", ".db");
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
    @Autowired BuildingSecurityAssignmentRepository assignments;
    @Autowired JwtService jwt;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name) {
        u.setName(name);
        u.setEmail(name + "@parceltest.local");
        u.setPassword("unused-test-hash");
        u.setRole(u instanceof Manager ? "MANAGER" : u instanceof SecurityStaff ? "SECURITY"
                : u instanceof Admin ? "ADMIN" : u instanceof Staff ? "STAFF" : "RESIDENT");
        u.setPhoneNumber("+8801700778899");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("Parcel Test Road");
        b.setTotalFloors(3);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private Apartment flat(Building b, String unit, Resident resident) {
        Floor f = new Floor();
        f.setBuilding(b);
        f.setFloorNumber(1);
        f.setBlockWing(unit + "-wing");
        f = floors.saveAndFlush(f);

        Apartment a = new Apartment();
        a.setBuilding(b);
        a.setFloor(f);
        a.setUnitNumber(unit);
        a.setSizeSqft(BigDecimal.valueOf(900));
        a.setBhkType("2 BHK");
        if (resident != null) {
            a.setOccupancyStatus(OccupancyStatus.RENTED);
            a.setCurrentResident(resident);
        } else {
            a.setOccupancyStatus(OccupancyStatus.VACANT);
        }
        return apartments.saveAndFlush(a);
    }

    private void assignGuard(Building b, SecurityStaff guard) {
        BuildingSecurityAssignment a = new BuildingSecurityAssignment();
        a.setId(new BuildingSecurityAssignmentId(b.getId(), guard.getId()));
        a.setBuilding(b);
        a.setSecurityUser(guard);
        assignments.saveAndFlush(a);
    }

    private String bearer(User u) {
        return "Bearer " + jwt.getAccessToken(u);
    }

    private String logBody(Long apartmentId, String courier, String description) {
        return "{\"apartmentId\":" + apartmentId + ",\"courierName\":\"" + courier + "\",\"description\":\"" + description + "\"}";
    }

    @Test
    void parcelLifecycleLogCollectAndRoleViews() throws Exception {
        Manager manager = account(new Manager(), "parcel-mgr");
        Resident resident = account(new Resident(), "parcel-res");
        Resident otherResident = account(new Resident(), "parcel-other");
        SecurityStaff guard = account(new SecurityStaff(), "parcel-guard");
        Staff staff = account(new Staff(), "parcel-staff");

        Building tower = building("Parcel Tower", manager);
        Building otherTower = building("Other Parcel Tower", manager);
        Apartment flatA = flat(tower, "1A", resident);
        Apartment vacant = flat(tower, "1B", null);
        flat(otherTower, "9Z", otherResident);
        assignGuard(tower, guard);

        // Guard sees only flats with a resident in their assigned building
        mvc.perform(get("/api/parcels/units").header("Authorization", bearer(guard)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].unitNumber").value("1A"))
                .andExpect(jsonPath("$[0].residentName").value("parcel-res"))
                .andExpect(jsonPath("$[0].apartmentId").value(flatA.getId()));

        // Only security can log a parcel or list flat options
        mvc.perform(get("/api/parcels/units").header("Authorization", bearer(manager)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/parcels").header("Authorization", bearer(resident)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatA.getId(), "Pathao", "Small box")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/parcels").header("Authorization", bearer(manager)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatA.getId(), "Pathao", "Small box")))
                .andExpect(status().isForbidden());

        // Validation: courier name is required
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apartmentId\":" + flatA.getId() + ",\"courierName\":\"   \"}"))
                .andExpect(status().isBadRequest());

        // A vacant flat has no resident to collect the parcel
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(vacant.getId(), "Pathao", "Nobody home")))
                .andExpect(status().isBadRequest());

        // Guard logs a parcel for 1A. The code is not sent back to security.
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatA.getId(), "Pathao", "Small box")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.unitNumber").value("1A"))
                .andExpect(jsonPath("$.residentName").value("parcel-res"))
                .andExpect(jsonPath("$.courierName").value("Pathao"))
                .andExpect(jsonPath("$.loggedByName").value("parcel-guard"))
                .andExpect(jsonPath("$.pickupCode").isEmpty());

        // The resident sees only their own parcel, with a 4-digit pickup code
        MvcResult residentList = mvc.perform(get("/api/parcels").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].courierName").value("Pathao"))
                .andExpect(jsonPath("$[0].pickupCode").isNotEmpty())
                .andReturn();
        JsonNode residentParcel = json.readTree(residentList.getResponse().getContentAsString()).get(0);
        String pickupCode = residentParcel.get("pickupCode").asText();
        assertTrue(pickupCode.matches("\\d{4}"), "pickup code must be 4 digits but was " + pickupCode);

        // Other residents do not see it
        mvc.perform(get("/api/parcels").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Security and managers list the parcel but never see the code
        mvc.perform(get("/api/parcels").header("Authorization", bearer(guard)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].pickupCode").isEmpty());
        mvc.perform(get("/api/parcels").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].pickupCode").isEmpty());

        // Staff have no access to the register
        mvc.perform(get("/api/parcels").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // Only security can hand over a parcel, and the code format is checked
        String collectBody = "{\"code\":\"" + pickupCode + "\"}";
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(resident)).contentType(MediaType.APPLICATION_JSON)
                        .content(collectBody))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"12\"}"))
                .andExpect(status().isBadRequest());

        // A wrong code is rejected
        String wrongCode = pickupCode.equals("0000") ? "1111" : "0000";
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + wrongCode + "\"}"))
                .andExpect(status().isNotFound());

        // The resident's code marks the parcel collected
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content(collectBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COLLECTED"))
                .andExpect(jsonPath("$.unitNumber").value("1A"))
                .andExpect(jsonPath("$.residentName").value("parcel-res"))
                .andExpect(jsonPath("$.collectedByName").value("parcel-guard"))
                .andExpect(jsonPath("$.pickupCode").isEmpty());

        // The same code cannot be used a second time
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(guard)).contentType(MediaType.APPLICATION_JSON)
                        .content(collectBody))
                .andExpect(status().isNotFound());

        // After collection the resident sees the status and no longer sees the code
        mvc.perform(get("/api/parcels").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("COLLECTED"))
                .andExpect(jsonPath("$[0].pickupCode").isEmpty())
                .andExpect(jsonPath("$[0].collectedByName").value("parcel-guard"));
    }

    @Test
    void crossBuildingIsolationAndEmptyStates() throws Exception {
        Manager managerA = account(new Manager(), "parcel-mgrA");
        Manager managerB = account(new Manager(), "parcel-mgrB");
        Admin admin = account(new Admin(), "parcel-admin");
        Resident residentA = account(new Resident(), "parcel-resA");
        Resident residentB = account(new Resident(), "parcel-resB");
        SecurityStaff guardA = account(new SecurityStaff(), "parcel-guardA");
        SecurityStaff guardB = account(new SecurityStaff(), "parcel-guardB");
        SecurityStaff loner = account(new SecurityStaff(), "parcel-loner");

        Building towerA = building("Tower A Parcels", managerA);
        Building towerB = building("Tower B Parcels", managerB);
        Apartment flatA = flat(towerA, "2A", residentA);
        Apartment flatB = flat(towerB, "2B", residentB);
        assignGuard(towerA, guardA);
        assignGuard(towerB, guardB);

        // A guard who is not assigned to any building sees no flats and cannot log
        mvc.perform(get("/api/parcels/units").header("Authorization", bearer(loner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(post("/api/parcels").header("Authorization", bearer(loner)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatA.getId(), "Pathao", "Small box")))
                .andExpect(status().isForbidden());

        // Guard A cannot log a parcel for a flat in Tower B
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guardA)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatB.getId(), "Amazon", "Wrong tower")))
                .andExpect(status().isForbidden());

        // Guard A cannot log for an apartment that does not exist
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guardA)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(999999L, "Amazon", "Missing flat")))
                .andExpect(status().isNotFound());

        // Guard B logs a parcel in Tower B
        mvc.perform(post("/api/parcels").header("Authorization", bearer(guardB)).contentType(MediaType.APPLICATION_JSON)
                        .content(logBody(flatB.getId(), "Amazon", "Book envelope")))
                .andExpect(status().isCreated());

        String codeB = json.readTree(
                        mvc.perform(get("/api/parcels").header("Authorization", bearer(residentB)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(1)))
                                .andReturn()
                                .getResponse().getContentAsString())
                .get(0).get("pickupCode").asText();

        // Guard A cannot hand over a Tower B parcel with Tower B's code
        mvc.perform(post("/api/parcels/collect").header("Authorization", bearer(guardA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + codeB + "\"}"))
                .andExpect(status().isNotFound());

        // Managers only see parcels in the buildings they manage
        mvc.perform(get("/api/parcels").header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/parcels").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].unitNumber").value("2B"));

        // Admin sees parcels across all buildings (this test class shares one database,
        // so the parcel from the first test is also listed)
        mvc.perform(get("/api/parcels").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].unitNumber", hasItem("2B")));

        // Guard A lists only their own building's parcels
        mvc.perform(get("/api/parcels").header("Authorization", bearer(guardA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Resident A has no parcels
        mvc.perform(get("/api/parcels").header("Authorization", bearer(residentA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
