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
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class PollsApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-polls-test-", ".db");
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
    @Autowired PollRepository polls;
    @Autowired JwtService jwt;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name) {
        u.setName(name);
        u.setEmail(name + "@polltest.local");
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
        b.setAddress("Poll Test Road");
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

    private String pollBody(Long buildingId, String question, String optionsJson, Instant closesAt) {
        StringBuilder sb = new StringBuilder("{");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        sb.append("\"question\":\"").append(question).append("\",");
        sb.append("\"options\":").append(optionsJson);
        if (closesAt != null) sb.append(",\"closesAt\":\"").append(closesAt).append("\"");
        sb.append("}");
        return sb.toString();
    }

    private MvcResult createPollRaw(User manager, String body) throws Exception {
        return mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
    }

    @Test
    void pollLifecycleRolesResultsAndVotes() throws Exception {
        Manager manager = account(new Manager(), "poll-mgr");
        Resident resident = account(new Resident(), "poll-res");
        Resident otherResident = account(new Resident(), "poll-other");
        SecurityStaff guard = account(new SecurityStaff(), "poll-guard");
        Staff staff = account(new Staff(), "poll-staff");

        Building tower = building("Poll Tower", manager);
        flat(tower, "1A", resident);
        flat(tower, "1B", otherResident);

        Instant future = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        String options = "[\"Blue\",\"Green\"]";

        // Only residents, managers, admins can use polls
        mvc.perform(get("/api/polls").header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/polls").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // Residents cannot publish; managers cannot vote
        mvc.perform(post("/api/polls").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", options, future)))
                .andExpect(status().isForbidden());

        // Validation
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "  ", options, future)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", "[\"Blue\"]", future)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", "[\"Blue\",\"  \"]", future)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", "[\"Blue\",\"blue\"]", future)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", options,
                                Instant.now().minus(1, ChronoUnit.DAYS))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(null, "Paint colour?", options, future)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/polls").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(tower.getId(), "Paint colour?", options, null)))
                .andExpect(status().isBadRequest());

        // Manager publishes a poll
        MvcResult created = createPollRaw(manager,
                pollBody(tower.getId(), "Paint colour?", options, future));
        String createdJson = created.getResponse().getContentAsString();
        long pollId = json.readTree(createdJson).get("id").asLong();
        long blueId = json.readTree(createdJson).get("options").get(0).get("id").asLong();
        long greenId = json.readTree(createdJson).get("options").get(1).get("id").asLong();

        mvc.perform(get("/api/polls/" + pollId).header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildingId").value(tower.getId()))
                .andExpect(jsonPath("$.buildingName").value("Poll Tower"))
                .andExpect(jsonPath("$.question").value("Paint colour?"))
                .andExpect(jsonPath("$.options", hasSize(2)))
                .andExpect(jsonPath("$.options[0].label").value("Blue"))
                .andExpect(jsonPath("$.closed").value(false))
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(0))
                .andExpect(jsonPath("$.createdByName").value("poll-mgr"));

        // A second poll's option for the wrong-poll validation
        MvcResult second = createPollRaw(manager,
                pollBody(tower.getId(), "Festival budget?", "[\"Yes\",\"No\"]", future));
        long secondOptionId = json.readTree(second.getResponse().getContentAsString())
                .get("options").get(0).get("id").asLong();

        // Resident sees the poll but results are hidden while open
        mvc.perform(get("/api/polls?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/polls/" + pollId).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closed").value(false))
                .andExpect(jsonPath("$.resultsVisible").value(false))
                .andExpect(jsonPath("$.totalVotes").value(nullValue()))
                .andExpect(jsonPath("$.options[0].voteCount").value(nullValue()))
                .andExpect(jsonPath("$.myVoteOptionId").value(nullValue()));

        // Managers cannot vote
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + blueId + "}"))
                .andExpect(status().isForbidden());

        // Resident votes for an option from another poll: rejected
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + secondOptionId + "}"))
                .andExpect(status().isBadRequest());

        // Resident votes once; second vote is rejected
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + blueId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myVoteOptionId").value(blueId))
                .andExpect(jsonPath("$.resultsVisible").value(false));
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + greenId + "}"))
                .andExpect(status().isConflict());

        // Another resident votes for green
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(otherResident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + greenId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myVoteOptionId").value(greenId));

        // Manager always sees results
        mvc.perform(get("/api/polls/" + pollId).header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(2))
                .andExpect(jsonPath("$.options[0].voteCount").value(1))
                .andExpect(jsonPath("$.options[1].voteCount").value(1));

        // Close the poll: residents now see results, but cannot vote
        Poll poll = polls.findById(pollId).orElseThrow();
        poll.setClosesAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        polls.saveAndFlush(poll);

        Resident third = account(new Resident(), "poll-third");
        flat(tower, "1C", third);
        mvc.perform(get("/api/polls/" + pollId).header("Authorization", bearer(third)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closed").value(true))
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(2))
                .andExpect(jsonPath("$.options[0].voteCount").value(1));
        mvc.perform(post("/api/polls/" + pollId + "/vote").header("Authorization", bearer(third))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + blueId + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crossBuildingIsolationForPolls() throws Exception {
        Manager managerA = account(new Manager(), "poll-mgrA");
        Manager managerB = account(new Manager(), "poll-mgrB");
        Resident residentA = account(new Resident(), "poll-resA");
        Resident residentB = account(new Resident(), "poll-resB");

        Building towerA = building("Poll Tower A", managerA);
        Building towerB = building("Poll Tower B", managerB);
        flat(towerA, "1A", residentA);
        flat(towerB, "1B", residentB);

        Instant future = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        MvcResult created = createPollRaw(managerA,
                pollBody(towerA.getId(), "Tower A choice", "[\"Yes\",\"No\"]", future));
        String createdJson = created.getResponse().getContentAsString();
        long pollA = json.readTree(createdJson).get("id").asLong();
        long optionA = json.readTree(createdJson).get("options").get(0).get("id").asLong();

        // Manager B cannot create a poll in tower A
        mvc.perform(post("/api/polls").header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pollBody(towerA.getId(), "Bad", "[\"Yes\",\"No\"]", future)))
                .andExpect(status().isForbidden());

        // Resident B cannot see, open, or vote on tower A's poll
        mvc.perform(get("/api/polls/" + pollA).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/polls/" + pollA + "/vote").header("Authorization", bearer(residentB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + optionA + "}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/polls?buildingId=" + towerA.getId()).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/polls").header("Authorization", bearer(residentB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/polls").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Resident A sees own building's poll
        mvc.perform(get("/api/polls").header("Authorization", bearer(residentA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(pollA));

        // Unknown poll is 404
        mvc.perform(get("/api/polls/999999").header("Authorization", bearer(residentA)))
                .andExpect(status().isNotFound());
    }
}
