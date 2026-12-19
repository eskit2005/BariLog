package com.barilog;

import com.barilog.entities.*;
import com.barilog.events.IncidentReportedEvent;
import com.barilog.events.IncidentResolvedEvent;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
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
@RecordApplicationEvents
class IncidentApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-incident-test-", ".db");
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
    @Autowired ApplicationEvents events;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name) {
        u.setName(name);
        u.setEmail(name + "@incidenttest.local");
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
        b.setAddress("Incident Test Road");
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

    private String reportBody(Long buildingId, Long apartmentId, String type, String note) {
        StringBuilder sb = new StringBuilder("{");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        if (apartmentId != null) sb.append("\"apartmentId\":").append(apartmentId).append(",");
        sb.append("\"type\":\"").append(type).append("\",\"note\":\"").append(note).append("\"}");
        return sb.toString();
    }

    @Test
    void incidentLifecycleReportListResolveAndEvents() throws Exception {
        Manager manager = account(new Manager(), "incident-mgr");
        Resident resident = account(new Resident(), "incident-res");
        Resident owner = account(new Resident(), "incident-owner");
        Resident neighbour = account(new Resident(), "incident-neighbour");
        Resident otherResident = account(new Resident(), "incident-other");
        SecurityStaff guard = account(new SecurityStaff(), "incident-guard");
        Staff staff = account(new Staff(), "incident-staff");

        Building tower = building("Incident Tower", manager);
        Building otherTower = building("Other Incident Tower", manager);
        Apartment flatA = flat(tower, "1A", resident);
        flatA.setOwner(owner);
        apartments.saveAndFlush(flatA);
        flat(tower, "1B", neighbour);
        Apartment flatOther = flat(otherTower, "9Z", otherResident);
        assignGuard(tower, guard);

        // A resident reports an incident for their own flat; no building id is needed
        MvcResult created = mvc.perform(post("/api/incidents").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(null, null, "WATER_LEAKAGE", "Water on the corridor floor")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.type").value("WATER_LEAKAGE"))
                .andExpect(jsonPath("$.buildingName").value("Incident Tower"))
                .andExpect(jsonPath("$.unitNumber").value("1A"))
                .andExpect(jsonPath("$.reporterName").value("incident-res"))
                .andExpect(jsonPath("$.reporterRole").value("RESIDENT"))
                .andReturn();
        long firstId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // The event for Feature 18 is published with the incident details
        IncidentReportedEvent reported = events.stream(IncidentReportedEvent.class)
                .filter(e -> e.getIncidentId() == firstId).findFirst().orElse(null);
        assertNotNull(reported, "IncidentReportedEvent must be published");
        assertEquals("Incident Tower", reported.getBuildingName());
        assertEquals(tower.getId(), reported.getBuildingId());
        assertEquals("WATER_LEAKAGE", reported.getType());
        assertEquals("incident-res", reported.getReporterName());
        assertEquals("RESIDENT", reported.getReporterRole());

        // Validation: type and note are required
        mvc.perform(post("/api/incidents").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"No type\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/incidents").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"OTHER\",\"note\":\"   \"}"))
                .andExpect(status().isBadRequest());

        // A resident cannot report for another building or another flat
        mvc.perform(post("/api/incidents").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(otherTower.getId(), null, "POWER_FAILURE", "Wrong building")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/incidents").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(null, flatOther.getId(), "OTHER", "Wrong flat")))
                .andExpect(status().isBadRequest());

        // A guard can report for their assigned building, with or without a flat
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(tower.getId(), null, "SECURITY_CONCERN", "Gate light is off")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.unitNumber").isEmpty())
                .andExpect(jsonPath("$.reporterRole").value("SECURITY"));
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(tower.getId(), flatA.getId(), "POWER_FAILURE", "No power in 1A")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unitNumber").value("1A"));

        // Guard rules: building is required, must be assigned, flat must be in that building
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(null, null, "OTHER", "No building")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(otherTower.getId(), null, "OTHER", "Not assigned")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(tower.getId(), flatOther.getId(), "OTHER", "Flat in other tower")))
                .andExpect(status().isBadRequest());

        // Staff have no access
        mvc.perform(get("/api/incidents").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/incidents").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(tower.getId(), null, "OTHER", "Staff")))
                .andExpect(status().isForbidden());

        // The tenant and the owner of flat 1A see only incidents of flat 1A, newest first
        mvc.perform(get("/api/incidents").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].note").value("No power in 1A"))
                .andExpect(jsonPath("$[1].note").value("Water on the corridor floor"));
        mvc.perform(get("/api/incidents").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].note").value("No power in 1A"));

        // A tenant of another flat in the same building sees none of flat 1A's incidents
        mvc.perform(get("/api/incidents").header("Authorization", bearer(neighbour)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Security personnel see the whole incident log of their assigned building
        mvc.perform(get("/api/incidents").header("Authorization", bearer(guard)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].note").value("No power in 1A"))
                .andExpect(jsonPath("$[1].note").value("Gate light is off"));

        // The manager sees all incidents of the building, including the building-wide one
        mvc.perform(get("/api/incidents").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[2].note").value("Water on the corridor floor"));

        // A resident of another building sees nothing
        mvc.perform(get("/api/incidents").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Only managers/admins can resolve
        mvc.perform(patch("/api/incidents/" + firstId + "/resolve").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolutionNote\":\"Done\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/incidents/" + firstId + "/resolve").header("Authorization", bearer(guard))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolutionNote\":\"Done\"}"))
                .andExpect(status().isForbidden());

        // The manager resolves it with a note; the resolved event is published
        mvc.perform(patch("/api/incidents/" + firstId + "/resolve").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolutionNote\":\"Pipe fixed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedByName").value("incident-mgr"))
                .andExpect(jsonPath("$.resolutionNote").value("Pipe fixed"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        IncidentResolvedEvent resolved = events.stream(IncidentResolvedEvent.class)
                .filter(e -> e.getIncidentId() == firstId).findFirst().orElse(null);
        assertNotNull(resolved, "IncidentResolvedEvent must be published");
        assertEquals("incident-mgr", resolved.getResolvedByName());
        assertEquals(tower.getId(), resolved.getBuildingId());

        // The same incident cannot be resolved twice
        mvc.perform(patch("/api/incidents/" + firstId + "/resolve").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crossBuildingIsolationAndAdminResolve() throws Exception {
        Manager managerA = account(new Manager(), "incident-mgrA");
        Manager managerB = account(new Manager(), "incident-mgrB");
        Admin admin = account(new Admin(), "incident-admin");
        Resident residentA = account(new Resident(), "incident-resA");
        Resident residentB = account(new Resident(), "incident-resB");
        SecurityStaff guardA = account(new SecurityStaff(), "incident-guardA");
        SecurityStaff guardB = account(new SecurityStaff(), "incident-guardB");

        Building towerA = building("Tower A Incidents", managerA);
        Building towerB = building("Tower B Incidents", managerB);
        flat(towerA, "3A", residentA);
        flat(towerB, "3B", residentB);
        assignGuard(towerA, guardA);
        assignGuard(towerB, guardB);

        MvcResult resA = mvc.perform(post("/api/incidents").header("Authorization", bearer(residentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(null, null, "POWER_FAILURE", "Lift dead in A")))
                .andExpect(status().isCreated()).andReturn();
        long incidentA = json.readTree(resA.getResponse().getContentAsString()).get("id").asLong();
        MvcResult resB = mvc.perform(post("/api/incidents").header("Authorization", bearer(guardB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(towerB.getId(), null, "SECURITY_CONCERN", "Door open in B")))
                .andExpect(status().isCreated()).andReturn();
        long incidentB = json.readTree(resB.getResponse().getContentAsString()).get("id").asLong();
        // A tenant reports for their own flat in Tower B
        mvc.perform(post("/api/incidents").header("Authorization", bearer(residentB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(null, null, "WATER_LEAKAGE", "Leak in 3B")))
                .andExpect(status().isCreated());

        // Guard A cannot report in Tower B
        mvc.perform(post("/api/incidents").header("Authorization", bearer(guardA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(towerB.getId(), null, "OTHER", "Wrong tower")))
                .andExpect(status().isForbidden());

        // Lists are scoped to own building
        mvc.perform(get("/api/incidents").header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].note").value("Lift dead in A"));
        mvc.perform(get("/api/incidents").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].note").value("Leak in 3B"));
        // A guard sees all incidents of their assigned building only
        mvc.perform(get("/api/incidents").header("Authorization", bearer(guardA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].note").value("Lift dead in A"));
        // A resident sees their own flat's incident, but not the building-wide one
        mvc.perform(get("/api/incidents").header("Authorization", bearer(residentB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].note").value("Leak in 3B"));

        // A manager cannot resolve another building's incident
        mvc.perform(patch("/api/incidents/" + incidentB + "/resolve").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        // Admin sees all buildings and can resolve any incident
        mvc.perform(get("/api/incidents").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].note", hasItem("Lift dead in A")))
                .andExpect(jsonPath("$[*].note", hasItem("Door open in B")));
        mvc.perform(patch("/api/incidents/" + incidentA + "/resolve").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedByName").value("incident-admin"))
                .andExpect(jsonPath("$.resolutionNote").isEmpty());

        // Unknown incident -> 404
        mvc.perform(patch("/api/incidents/999999/resolve").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }
}
