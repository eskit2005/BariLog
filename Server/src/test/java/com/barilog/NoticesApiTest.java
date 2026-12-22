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
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class NoticesApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-notices-test-", ".db");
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
        u.setEmail(name + "@noticetest.local");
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
        b.setAddress("Notice Test Road");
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

    private String noticeBody(Long buildingId, String title, String body, String category, Instant expiresAt) {
        StringBuilder sb = new StringBuilder("{");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        sb.append("\"title\":\"").append(title).append("\",");
        sb.append("\"body\":\"").append(body).append("\",");
        sb.append("\"category\":\"").append(category).append("\"");
        if (expiresAt != null) sb.append(",\"expiresAt\":\"").append(expiresAt).append("\"");
        sb.append("}");
        return sb.toString();
    }

    private long createNotice(User manager, String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/notices").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void noticeLifecycleRolesAndReadReceipts() throws Exception {
        Manager manager = account(new Manager(), "ntc-mgr");
        Resident resident = account(new Resident(), "ntc-res");
        Resident otherResident = account(new Resident(), "ntc-other");
        SecurityStaff guard = account(new SecurityStaff(), "ntc-guard");
        Staff staff = account(new Staff(), "ntc-staff");

        Building tower = building("Notice Tower", manager);
        flat(tower, "1A", resident);
        flat(tower, "1B", otherResident);

        // Only residents, managers, admins can use the noticeboard
        mvc.perform(get("/api/notices").header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notices").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // Residents cannot publish
        mvc.perform(post("/api/notices").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "Hello", "Body", "GENERAL", null)))
                .andExpect(status().isForbidden());

        // Validation: blank title, short body, bad category, missing building
        mvc.perform(post("/api/notices").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "  ", "Body", "GENERAL", null)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/notices").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "Title", "Body", "UNKNOWN", null)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/notices").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(null, "Title", "Body", "GENERAL", null)))
                .andExpect(status().isBadRequest());

        // Manager publishes an urgent notice
        MvcResult created = mvc.perform(post("/api/notices").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "Water shutoff", "Water will be off from 9am to noon.", "URGENT", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value(tower.getId()))
                .andExpect(jsonPath("$.title").value("Water shutoff"))
                .andExpect(jsonPath("$.category").value("URGENT"))
                .andExpect(jsonPath("$.archived").value(false))
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.readCount").value(0))
                .andExpect(jsonPath("$.createdByName").value("ntc-mgr"))
                .andReturn();
        long noticeId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        long generalId = createNotice(manager,
                noticeBody(tower.getId(), "AGM date", "AGM will be held next Friday.", "AGM", null));

        // Resident lists building notices and filters by category
        mvc.perform(get("/api/notices?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId() + "&category=URGENT")
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(noticeId));

        // Mark read is recorded once per resident
        mvc.perform(patch("/api/notices/" + noticeId + "/read").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readCount").value(1));
        mvc.perform(patch("/api/notices/" + noticeId + "/read").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(1));

        // Other resident sees own unread state; manager sees read count
        mvc.perform(get("/api/notices/" + noticeId).header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.readCount").value(1));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(jsonPath("$[?(@.id == " + noticeId + ")].read").value(true));
        mvc.perform(patch("/api/notices/" + noticeId + "/read").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(2));

        // Manager edits the notice
        mvc.perform(put("/api/notices/" + noticeId).header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "Water shutoff update", "Water will be off from 10am to 1pm.", "URGENT", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Water shutoff update"))
                .andExpect(jsonPath("$.body").value("Water will be off from 10am to 1pm."));

        // Resident cannot edit or archive
        mvc.perform(put("/api/notices/" + noticeId).header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(tower.getId(), "Hacked", "Body", "GENERAL", null)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/notices/" + noticeId + "/archive").header("Authorization", bearer(resident)))
                .andExpect(status().isForbidden());

        // Archive hides the notice from residents, manager still sees it with includeArchived
        mvc.perform(patch("/api/notices/" + noticeId + "/archive").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(generalId));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId()).header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId() + "&includeArchived=true")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/notices/" + noticeId).header("Authorization", bearer(resident)))
                .andExpect(status().isNotFound());

        // Restore makes it visible again
        mvc.perform(patch("/api/notices/" + noticeId + "/restore").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));
        mvc.perform(get("/api/notices/" + noticeId).header("Authorization", bearer(resident)))
                .andExpect(status().isOk());

        // Expired notices are hidden from residents but visible to managers
        Instant past = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        long expiredId = createNotice(manager,
                noticeBody(tower.getId(), "Old event", "This event already passed.", "SOCIAL", past));
        mvc.perform(get("/api/notices?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/notices/" + expiredId).header("Authorization", bearer(resident)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/notices/" + expiredId).header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());
    }

    @Test
    void crossBuildingIsolationForNotices() throws Exception {
        Manager managerA = account(new Manager(), "ntc-mgrA");
        Manager managerB = account(new Manager(), "ntc-mgrB");
        Resident residentA = account(new Resident(), "ntc-resA");
        Resident residentB = account(new Resident(), "ntc-resB");

        Building towerA = building("Notice Tower A", managerA);
        Building towerB = building("Notice Tower B", managerB);
        flat(towerA, "1A", residentA);
        flat(towerB, "1B", residentB);

        long noticeA = createNotice(managerA,
                noticeBody(towerA.getId(), "Tower A news", "Only for tower A.", "GENERAL", null));

        // Manager B cannot publish to or manage tower A
        mvc.perform(post("/api/notices").header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(towerA.getId(), "Bad", "Not allowed", "GENERAL", null)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/notices/" + noticeA).header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeBody(towerA.getId(), "Bad", "Not allowed", "GENERAL", null)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/notices/" + noticeA + "/archive").header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        // Resident B cannot see, read or confirm tower A's notice
        mvc.perform(get("/api/notices/" + noticeA).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/notices/" + noticeA + "/read").header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notices?buildingId=" + towerA.getId()).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notices").header("Authorization", bearer(residentB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/notices").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Resident A sees own building notice
        mvc.perform(get("/api/notices").header("Authorization", bearer(residentA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(noticeA));
        // Unknown notice is 404
        mvc.perform(get("/api/notices/999999").header("Authorization", bearer(residentA)))
                .andExpect(status().isNotFound());
    }
}
