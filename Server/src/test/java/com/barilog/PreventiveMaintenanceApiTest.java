package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
import com.barilog.services.PreventiveMaintenanceSchedulerJob;
import com.barilog.services.PreventiveMaintenanceService;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class PreventiveMaintenanceApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-r11-pm-test-", ".db");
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
    @Autowired PreventiveScheduleRepository schedules;
    @Autowired PreventiveWorkOrderRepository workOrders;
    @Autowired PreventiveMaintenanceService pmService;
    @Autowired PreventiveMaintenanceSchedulerJob schedulerJob;
    @Autowired JwtService jwt;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String prefix, String roleName) {
        u.setName(prefix);
        u.setEmail(prefix + "@r11test.local");
        u.setPassword("unused-test-hash");
        u.setRole(roleName);
        u.setPhoneNumber("+8801711223344");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("R11 Maintenance Road");
        b.setTotalFloors(8);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private String bearer(User user) {
        return "Bearer " + jwt.getAccessToken(user);
    }

    @Test
    void recurrenceCalculationsAreAccurate() {
        LocalDate base = LocalDate.of(2026, 1, 31);
        assertEquals(LocalDate.of(2026, 2, 7), RecurrencePattern.WEEKLY.nextDate(base));
        assertEquals(LocalDate.of(2026, 2, 28), RecurrencePattern.MONTHLY.nextDate(base));
        assertEquals(LocalDate.of(2026, 4, 30), RecurrencePattern.QUARTERLY.nextDate(base));
        assertEquals(LocalDate.of(2027, 1, 31), RecurrencePattern.ANNUALLY.nextDate(base));
    }

    @Test
    void scheduleLifecycleOverdueCatchupDeduplicationChecklistAndSignOff() throws Exception {
        Manager mgrA = account(new Manager(), "r11-mgrA", "MANAGER");
        Staff techA = account(new Staff(), "r11-techA", "STAFF");
        Building towerA = building("R11 Tower A", mgrA);
        String mgrAToken = bearer(mgrA);
        String techAToken = bearer(techA);

        // 1. Manager creates a MONTHLY schedule starting 2026-10-01 with checklist items
        MvcResult createRes = mvc.perform(post("/api/preventive-maintenance/schedules")
                        .header("Authorization", mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "title": "Elevator Safety Check",
                                  "equipmentName": "Passenger Lift 1",
                                  "description": "Verify interlocks, brakes, and alarm",
                                  "recurrencePattern": "MONTHLY",
                                  "startDate": "2026-10-01",
                                  "assignedStaffId": %d,
                                  "checklistName": "Lift Safety Checklist",
                                  "checklistItems": [
                                    {"itemLabel": "Check emergency alarm", "isRequired": true},
                                    {"itemLabel": "Check door sensors", "isRequired": true},
                                    {"itemLabel": "Inspect cab lighting", "isRequired": false}
                                  ]
                                }
                                """.formatted(towerA.getId(), techA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Elevator Safety Check"))
                .andExpect(jsonPath("$.nextDueDate").value("2026-10-01"))
                .andExpect(jsonPath("$.checklistItems", hasSize(3)))
                .andReturn();

        long scheduleId = json.readTree(createRes.getResponse().getContentAsString()).get("id").asLong();

        // 2. Generate due work orders as of 2026-12-15 (overdue catch-up: Oct 1, Nov 1, Dec 1)
        mvc.perform(post("/api/preventive-maintenance/generate-due")
                        .param("buildingId", String.valueOf(towerA.getId()))
                        .param("asOfDate", "2026-12-15")
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedCount").value(3));

        // Next due date advanced to 2027-01-01
        PreventiveSchedule updatedSched = schedules.findById(scheduleId).orElseThrow();
        assertEquals(LocalDate.of(2027, 1, 1), updatedSched.getNextDueDate());

        // 3. Repeated execution on the same date creates ZERO duplicates
        mvc.perform(post("/api/preventive-maintenance/generate-due")
                        .param("buildingId", String.valueOf(towerA.getId()))
                        .param("asOfDate", "2026-12-15")
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedCount").value(0));
        assertEquals(0, pmService.generateDueWorkOrders(LocalDate.of(2026, 12, 15)));

        // Staff A retrieves assigned work orders and verifies 3 generated orders exist
        MvcResult woListRes = mvc.perform(get("/api/preventive-maintenance/work-orders")
                        .header("Authorization", techAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andReturn();
        JsonNode woArr = json.readTree(woListRes.getResponse().getContentAsString());
        long decWorkOrderId = woArr.get(0).get("id").asLong();
        long item1Id = woArr.get(0).get("checklistResults").get(0).get("id").asLong();
        long item2Id = woArr.get(0).get("checklistResults").get(1).get("id").asLong();
        long item3Id = woArr.get(0).get("checklistResults").get(2).get("id").asLong();

        // 4. Attempting completion while required items are PENDING is rejected (400)
        mvc.perform(post("/api/preventive-maintenance/work-orders/" + decWorkOrderId + "/complete")
                        .header("Authorization", techAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completionNotes\":\"Too early\"}"))
                .andExpect(status().isBadRequest());

        // 5. Staff records partial checklist progress -> transitions status to IN_PROGRESS
        mvc.perform(put("/api/preventive-maintenance/work-orders/" + decWorkOrderId + "/checklist")
                        .header("Authorization", techAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "results": [
                                    {"resultId": %d, "resultStatus": "PASS", "notes": "Bell loud and clear"}
                                  ]
                                }
                                """.formatted(item1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.checklistResults[0].resultStatus").value("PASS"));

        // 6. Staff completes remaining required item & signs off
        mvc.perform(post("/api/preventive-maintenance/work-orders/" + decWorkOrderId + "/complete")
                        .header("Authorization", techAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "completionNotes": "All lift safety checks passed",
                                  "results": [
                                    {"resultId": %d, "resultStatus": "PASS", "notes": "Sensor responsive"},
                                    {"resultId": %d, "resultStatus": "NA", "notes": "Not applicable"}
                                  ]
                                }
                                """.formatted(item2Id, item3Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedByName").value("r11-techA"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.completionNotes").value("All lift safety checks passed"))
                .andExpect(jsonPath("$.checklistResults[1].resultStatus").value("PASS"));

        // Completed work order cannot be modified or re-completed
        mvc.perform(put("/api/preventive-maintenance/work-orders/" + decWorkOrderId + "/checklist")
                        .header("Authorization", techAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"results":[{"resultId":%d,"resultStatus":"FAIL","notes":"Tamper"}]}
                                """.formatted(item1Id)))
                .andExpect(status().isBadRequest());

        // 7. Calendar returns Dec 2026 generated work order and Jan 2027 projected scheduled item
        mvc.perform(get("/api/preventive-maintenance/calendar")
                        .param("year", "2026")
                        .param("month", "12")
                        .param("buildingId", String.valueOf(towerA.getId()))
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].generated").value(true))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));

        mvc.perform(get("/api/preventive-maintenance/calendar")
                        .param("year", "2027")
                        .param("month", "1")
                        .param("buildingId", String.valueOf(towerA.getId()))
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].generated").value(false))
                .andExpect(jsonPath("$[0].status").value("SCHEDULED"))
                .andExpect(jsonPath("$[0].scheduledDate").value("2027-01-01"));

        // 8. Editing schedule checklist preserves historical completed work order results
        mvc.perform(put("/api/preventive-maintenance/schedules/" + scheduleId)
                        .header("Authorization", mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "title": "Elevator Safety Check v2",
                                  "equipmentName": "Passenger Lift 1",
                                  "recurrencePattern": "MONTHLY",
                                  "startDate": "2026-10-01",
                                  "assignedStaffId": %d,
                                  "checklistItems": [
                                    {"itemLabel": "Brand new check item", "isRequired": true}
                                  ]
                                }
                                """.formatted(towerA.getId(), techA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Elevator Safety Check v2"));

        mvc.perform(get("/api/preventive-maintenance/work-orders/" + decWorkOrderId)
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checklistResults", hasSize(3)))
                .andExpect(jsonPath("$.checklistResults[0].itemLabel").value("Check emergency alarm"));

        // 9. Deactivated schedules do not generate new work orders even when due
        mvc.perform(patch("/api/preventive-maintenance/schedules/" + scheduleId + "/active")
                        .param("value", "false")
                        .header("Authorization", mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        assertEquals(0, pmService.generateDueWorkOrders(LocalDate.of(2027, 3, 1)));
    }

    @Test
    void rolePermissionsAndBuildingIsolationAreEnforced() throws Exception {
        Manager mgrA = account(new Manager(), "r11-iso-mgrA", "MANAGER");
        Manager mgrB = account(new Manager(), "r11-iso-mgrB", "MANAGER");
        Admin admin = account(new Admin(), "r11-iso-admin", "ADMIN");
        Staff staffA = account(new Staff(), "r11-iso-staffA", "STAFF");
        Staff staffB = account(new Staff(), "r11-iso-staffB", "STAFF");
        Resident resident = account(new Resident(), "r11-iso-res", "RESIDENT");
        SecurityStaff security = account(new SecurityStaff(), "r11-iso-sec", "SECURITY");

        Building buildingA = building("R11 Iso Building A", mgrA);
        Building buildingB = building("R11 Iso Building B", mgrB);

        String today = LocalDate.now().toString();
        MvcResult schedRes = mvc.perform(post("/api/preventive-maintenance/schedules")
                        .header("Authorization", bearer(mgrA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "title": "Generator Load Test",
                                  "equipmentName": "Backup Generator",
                                  "recurrencePattern": "WEEKLY",
                                  "startDate": "%s",
                                  "assignedStaffId": %d,
                                  "checklistItems": [
                                    {"itemLabel": "Check diesel tank", "isRequired": true}
                                  ]
                                }
                                """.formatted(buildingA.getId(), today, staffA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long schedId = json.readTree(schedRes.getResponse().getContentAsString()).get("id").asLong();

        // Background scheduler job generates today's due work order
        schedulerJob.runDailyWorkOrderGeneration();

        long woId = workOrders.findByBuildingIdOrderByScheduledDateDescIdDesc(buildingA.getId()).get(0).getId();

        // ADMIN can read Building A schedules and work orders
        mvc.perform(get("/api/preventive-maintenance/schedules")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // RESIDENT and SECURITY are denied on all endpoints
        for (User denied : new User[]{resident, security}) {
            String tok = bearer(denied);
            mvc.perform(get("/api/preventive-maintenance/schedules").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/preventive-maintenance/work-orders").header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/preventive-maintenance/calendar").header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/preventive-maintenance/work-orders/" + woId + "/complete").header("Authorization", tok))
                    .andExpect(status().isForbidden());
        }

        // STAFF cannot manage schedules or trigger due generation or assign staff
        mvc.perform(get("/api/preventive-maintenance/schedules").header("Authorization", bearer(staffA)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/preventive-maintenance/schedules")
                        .header("Authorization", bearer(staffA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"title":"X","equipmentName":"Y","recurrencePattern":"WEEKLY","startDate":"%s"}
                                """.formatted(buildingA.getId(), today)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/preventive-maintenance/generate-due").header("Authorization", bearer(staffA)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/preventive-maintenance/work-orders/" + woId + "/assign")
                        .header("Authorization", bearer(staffA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedStaffId\":" + staffB.getId() + "}"))
                .andExpect(status().isForbidden());

        // Unassigned STAFF (staffB) cannot see or touch Building A's work order
        mvc.perform(get("/api/preventive-maintenance/work-orders").header("Authorization", bearer(staffB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/preventive-maintenance/work-orders/" + woId).header("Authorization", bearer(staffB)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/preventive-maintenance/work-orders/" + woId + "/complete").header("Authorization", bearer(staffB)))
                .andExpect(status().isForbidden());

        // Manager B cannot access or mutate Manager A's building schedules or work orders
        mvc.perform(get("/api/preventive-maintenance/schedules")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", bearer(mgrB)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/preventive-maintenance/schedules/" + schedId)
                        .header("Authorization", bearer(mgrB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"title":"Hack","equipmentName":"Lift","recurrencePattern":"WEEKLY","startDate":"%s"}
                                """.formatted(buildingA.getId(), today)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/preventive-maintenance/schedules/" + schedId + "/active")
                        .param("value", "false")
                        .header("Authorization", bearer(mgrB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/preventive-maintenance/work-orders/" + woId).header("Authorization", bearer(mgrB)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/preventive-maintenance/work-orders/" + woId + "/complete").header("Authorization", bearer(mgrB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/preventive-maintenance/calendar")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", bearer(mgrB)))
                .andExpect(status().isForbidden());

        // Manager B CAN access Building B cleanly
        mvc.perform(get("/api/preventive-maintenance/schedules")
                        .param("buildingId", String.valueOf(buildingB.getId()))
                        .header("Authorization", bearer(mgrB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
