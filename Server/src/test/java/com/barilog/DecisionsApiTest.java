package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class DecisionsApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-decisions-test-", ".db");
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
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name) {
        u.setName(name);
        u.setEmail(name + "@decisiontest.local");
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
        b.setAddress("Decision Test Road");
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
        a.setOccupancyStatus(OccupancyStatus.RENTED);
        a.setCurrentResident(resident);
        return apartments.saveAndFlush(a);
    }

    private String bearer(User u) {
        return "Bearer " + jwt.getAccessToken(u);
    }

    private String decisionBody(Long buildingId, String title, String meetingDate,
                                String minutes, String resolution) {
        StringBuilder sb = new StringBuilder("{");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        sb.append("\"title\":\"").append(title).append("\",");
        if (meetingDate != null) sb.append("\"meetingDate\":\"").append(meetingDate).append("\",");
        sb.append("\"minutes\":\"").append(minutes).append("\",");
        sb.append("\"resolution\":\"").append(resolution).append("\"");
        sb.append("}");
        return sb.toString();
    }

    private long createDecision(User manager, String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void decisionLifecycleRolesAndReadConfirmations() throws Exception {
        Manager manager = account(new Manager(), "dec-mgr");
        Resident resident = account(new Resident(), "dec-res");
        Resident otherResident = account(new Resident(), "dec-other");
        SecurityStaff guard = account(new SecurityStaff(), "dec-guard");
        Staff staff = account(new Staff(), "dec-staff");

        Building tower = building("Decision Tower", manager);
        flat(tower, "1A", resident);
        flat(tower, "1B", otherResident);

        // Only residents, managers, admins can use decisions
        mvc.perform(get("/api/decisions").header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/decisions").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // Residents cannot record decisions
        mvc.perform(post("/api/decisions").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026", "2026-12-01", "Minutes", "Resolution")))
                .andExpect(status().isForbidden());

        // Validation: blank title, minutes, resolution, missing date, missing building
        mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "  ", "2026-12-01", "Minutes", "Resolution")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026", "2026-12-01", "  ", "Resolution")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026", "2026-12-01", "Minutes", "  ")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026", null, "Minutes", "Resolution")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(null, "AGM 2026", "2026-12-01", "Minutes", "Resolution")))
                .andExpect(status().isBadRequest());

        // Manager records AGM minutes and a binding resolution
        MvcResult created = mvc.perform(post("/api/decisions").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026", "2026-12-01",
                                "Members approved the annual budget.", "Lobby repainting is approved.")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value(tower.getId()))
                .andExpect(jsonPath("$.buildingName").value("Decision Tower"))
                .andExpect(jsonPath("$.title").value("AGM 2026"))
                .andExpect(jsonPath("$.meetingDate").value("2026-12-01"))
                .andExpect(jsonPath("$.resolution").value("Lobby repainting is approved."))
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.readCount").value(0))
                .andExpect(jsonPath("$.createdByName").value("dec-mgr"))
                .andReturn();
        long decisionId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Resident lists and reads it
        mvc.perform(get("/api/decisions?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(decisionId));
        mvc.perform(get("/api/decisions/" + decisionId).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minutes").value("Members approved the annual budget."))
                .andExpect(jsonPath("$.read").value(false));

        // Resident confirms read once; repeat does not double count
        mvc.perform(patch("/api/decisions/" + decisionId + "/read").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readCount").value(1));
        mvc.perform(patch("/api/decisions/" + decisionId + "/read").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(1));

        // Another resident sees own unread state; confirming raises count to 2
        mvc.perform(get("/api/decisions/" + decisionId).header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.readCount").value(1));
        mvc.perform(patch("/api/decisions/" + decisionId + "/read").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(2));

        // Manager sees read count and can edit
        mvc.perform(get("/api/decisions/" + decisionId).header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(2));
        mvc.perform(put("/api/decisions/" + decisionId).header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "AGM 2026 — amended", "2026-12-02",
                                "Minutes updated after correction.", "Lobby repainting is approved with blue paint.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("AGM 2026 — amended"))
                .andExpect(jsonPath("$.meetingDate").value("2026-12-02"))
                .andExpect(jsonPath("$.resolution").value("Lobby repainting is approved with blue paint."));

        // Resident cannot edit
        mvc.perform(put("/api/decisions/" + decisionId).header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(tower.getId(), "Hacked", "2026-12-02", "Minutes", "Resolution")))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossBuildingIsolationForDecisions() throws Exception {
        Manager managerA = account(new Manager(), "dec-mgrA");
        Manager managerB = account(new Manager(), "dec-mgrB");
        Resident residentA = account(new Resident(), "dec-resA");
        Resident residentB = account(new Resident(), "dec-resB");

        Building towerA = building("Decision Tower A", managerA);
        Building towerB = building("Decision Tower B", managerB);
        flat(towerA, "1A", residentA);
        flat(towerB, "1B", residentB);

        long decisionA = createDecision(managerA,
                decisionBody(towerA.getId(), "Tower A AGM", "2026-12-01", "Tower A minutes", "Tower A resolution"));

        // Manager B cannot record or edit tower A's decision
        mvc.perform(post("/api/decisions").header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(towerA.getId(), "Bad", "2026-12-01", "Minutes", "Resolution")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/decisions/" + decisionA).header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody(towerA.getId(), "Bad", "2026-12-01", "Minutes", "Resolution")))
                .andExpect(status().isForbidden());

        // Resident B cannot list, open, or confirm tower A's decision
        mvc.perform(get("/api/decisions/" + decisionA).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/decisions/" + decisionA + "/read").header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/decisions?buildingId=" + towerA.getId()).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/decisions").header("Authorization", bearer(residentB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/decisions").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Resident A sees own building's decision
        mvc.perform(get("/api/decisions").header("Authorization", bearer(residentA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(decisionA));

        // Unknown decision is 404
        mvc.perform(get("/api/decisions/999999").header("Authorization", bearer(residentA)))
                .andExpect(status().isNotFound());
    }
}
