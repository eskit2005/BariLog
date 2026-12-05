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

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ExpenseBudgetApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-r7-expense-test-", ".db");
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
    @Autowired BudgetCategoryRepository categories;
    @Autowired BudgetAllocationRepository allocations;
    @Autowired ExpenseRepository expenses;
    @Autowired JwtService jwt;
    @Autowired DataSource dataSource;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String emailPrefix, String roleName) {
        u.setName(emailPrefix);
        u.setEmail(emailPrefix + "@r7test.local");
        u.setPassword("unused-test-hash");
        u.setRole(roleName);
        u.setPhoneNumber("+8801700998877");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("R7 Test Avenue");
        b.setTotalFloors(5);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private String bearer(User user) {
        return "Bearer " + jwt.getAccessToken(user);
    }

    private Map<String, Long> categoryMap(String token, Long buildingId) throws Exception {
        MvcResult res = mvc.perform(get("/api/expenses/categories")
                        .param("buildingId", String.valueOf(buildingId))
                        .param("includeInactive", "true")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arr = json.readTree(res.getResponse().getContentAsString());
        Map<String, Long> map = new HashMap<>();
        for (JsonNode n : arr) {
            map.put(n.get("name").asText(), n.get("id").asLong());
        }
        return map;
    }

    @Test
    void roleAuthorizationMatrixAndCrossBuildingIsolation() throws Exception {
        Manager mgrA = account(new Manager(), "r7-mgrA", "MANAGER");
        Manager mgrB = account(new Manager(), "r7-mgrB", "MANAGER");
        Admin admin = account(new Admin(), "r7-admin", "ADMIN");
        Resident resident = account(new Resident(), "r7-res", "RESIDENT");
        Staff staff = account(new Staff(), "r7-staff", "STAFF");
        SecurityStaff security = account(new SecurityStaff(), "r7-sec", "SECURITY");

        Building buildingA = building("R7 Auth Tower A", mgrA);
        Building buildingB = building("R7 Auth Tower B", mgrB);

        String mgrAToken = bearer(mgrA);
        String mgrBToken = bearer(mgrB);
        String adminToken = bearer(admin);

        // Manager A lists categories (auto-provisions 5 defaults)
        Map<String, Long> catsA = categoryMap(mgrAToken, buildingA.getId());
        assertEquals(5, catsA.size());
        assertTrue(catsA.containsKey("Cleaning"));
        assertTrue(catsA.containsKey("Security Payroll"));
        assertTrue(catsA.containsKey("Generator Fuel"));
        assertTrue(catsA.containsKey("Elevator Maintenance"));
        assertTrue(catsA.containsKey("General Repairs"));

        // Manager A creates a custom category, an allocation, and an expense
        MvcResult customCatRes = mvc.perform(post("/api/expenses/categories")
                        .header("Authorization", mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId": %d, "name": "Landscaping", "description": "Garden upkeep"}
                                """.formatted(buildingA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long customCatId = json.readTree(customCatRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult allocRes = mvc.perform(post("/api/expenses/allocations")
                        .header("Authorization", mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "periodType": "MONTHLY",
                                  "budgetYear": 2026,
                                  "budgetMonth": 12,
                                  "allocatedAmount": 25000.00,
                                  "notes": "Dec landscaping"
                                }
                                """.formatted(buildingA.getId(), customCatId)))
                .andExpect(status().isCreated())
                .andReturn();
        long allocId = json.readTree(allocRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult expRes = mvc.perform(post("/api/expenses")
                        .header("Authorization", mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-05",
                                  "description": "Trimming plants",
                                  "amount": 4000.00,
                                  "vendorName": "Green Care",
                                  "voucherNumber": "VCH-100"
                                }
                                """.formatted(buildingA.getId(), customCatId)))
                .andExpect(status().isCreated())
                .andReturn();
        long expId = json.readTree(expRes.getResponse().getContentAsString()).get("id").asLong();

        // Admin is allowed on Building A
        mvc.perform(get("/api/expenses/overview")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .param("period", "MONTHLY")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAllocatedBudget").value(25000.0));

        // RESIDENT, STAFF, SECURITY are all denied across GET, POST, PUT, PATCH, DELETE
        for (User deniedUser : new User[]{resident, staff, security}) {
            String tok = bearer(deniedUser);
            mvc.perform(get("/api/expenses/categories").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/expenses/categories").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"Denied\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/expenses/categories/" + customCatId).header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"DeniedEdit\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(patch("/api/expenses/categories/" + customCatId + "/active").param("value", "false").header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/expenses/categories/" + customCatId).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/expenses/allocations").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"buildingId\":" + buildingA.getId() + ",\"categoryId\":" + customCatId + ",\"periodType\":\"ANNUAL\",\"budgetYear\":2026,\"allocatedAmount\":100}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/expenses/allocations/" + allocId).header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"allocatedAmount\":100}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/expenses").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"buildingId\":" + buildingA.getId() + ",\"categoryId\":" + customCatId + ",\"expenseDate\":\"2026-12-05\",\"description\":\"X\",\"amount\":100}"))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/expenses/" + expId).header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"buildingId\":" + buildingA.getId() + ",\"categoryId\":" + customCatId + ",\"expenseDate\":\"2026-12-05\",\"description\":\"X\",\"amount\":100}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/expenses/overview").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
        }

        // Cross-building isolation: Manager B denied on Building A's list, create, overview, AND individual resource IDs
        mvc.perform(get("/api/expenses/categories").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/expenses/categories").header("Authorization", mgrBToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"Intrusion\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/expenses/categories/" + customCatId).header("Authorization", mgrBToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tampered\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/expenses/categories/" + customCatId + "/active").param("value", "false").header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/expenses/categories/" + customCatId).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/allocations").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/expenses/allocations/" + allocId).header("Authorization", mgrBToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocatedAmount\":1.00}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/expenses/" + expId).header("Authorization", mgrBToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"categoryId\":" + customCatId + ",\"expenseDate\":\"2026-12-05\",\"description\":\"Tamper\",\"amount\":999}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/overview").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());

        // Cross-building category misuse: Manager B cannot attach Building A's category to Building B
        mvc.perform(post("/api/expenses")
                        .header("Authorization", mgrBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-05",
                                  "description": "Cross building",
                                  "amount": 500.00
                                }
                                """.formatted(buildingB.getId(), customCatId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void categoryManagementAndInactiveCategoryExpenseRules() throws Exception {
        Manager mgr = account(new Manager(), "r7-cat-mgr", "MANAGER");
        Building b = building("R7 Category Tower", mgr);
        String tok = bearer(mgr);

        Map<String, Long> defaults = categoryMap(tok, b.getId());
        long cleaningId = defaults.get("Cleaning");

        // Default categories cannot be renamed, deactivated, or deleted
        mvc.perform(put("/api/expenses/categories/" + cleaningId)
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed Cleaning\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/expenses/categories/" + cleaningId + "/active")
                        .param("value", "false")
                        .header("Authorization", tok))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/expenses/categories/" + cleaningId)
                        .header("Authorization", tok))
                .andExpect(status().isBadRequest());

        // Duplicate category (case-insensitive) is rejected with 409
        mvc.perform(post("/api/expenses/categories")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + b.getId() + ",\"name\":\"cleaning\"}"))
                .andExpect(status().isConflict());

        // Create two custom categories: one used, one unused
        MvcResult usedCatRes = mvc.perform(post("/api/expenses/categories")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + b.getId() + ",\"name\":\"Pest Control\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long usedCatId = json.readTree(usedCatRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult otherInactiveRes = mvc.perform(post("/api/expenses/categories")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + b.getId() + ",\"name\":\"Temp Signage\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long otherInactiveId = json.readTree(otherInactiveRes.getResponse().getContentAsString()).get("id").asLong();

        // Rename custom category
        mvc.perform(put("/api/expenses/categories/" + usedCatId)
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pest & Termite Control\",\"description\":\"Quarterly spray\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pest & Termite Control"));

        // Record an expense under usedCatId
        MvcResult expRes = mvc.perform(post("/api/expenses")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-03",
                                  "description": "Lobby spray",
                                  "amount": 2500.00
                                }
                                """.formatted(b.getId(), usedCatId)))
                .andExpect(status().isCreated())
                .andReturn();
        long expId = json.readTree(expRes.getResponse().getContentAsString()).get("id").asLong();

        // Used custom category cannot be deleted (409 Conflict)
        mvc.perform(delete("/api/expenses/categories/" + usedCatId).header("Authorization", tok))
                .andExpect(status().isConflict());

        // Deactivate both custom categories
        mvc.perform(patch("/api/expenses/categories/" + usedCatId + "/active").param("value", "false").header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));
        mvc.perform(patch("/api/expenses/categories/" + otherInactiveId + "/active").param("value", "false").header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        // Creating a new expense with an inactive category is rejected (400)
        mvc.perform(post("/api/expenses")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-04",
                                  "description": "New spray",
                                  "amount": 1000.00
                                }
                                """.formatted(b.getId(), usedCatId)))
                .andExpect(status().isBadRequest());

        // Editing an existing expense while retaining its existing inactive category is allowed (200)
        mvc.perform(put("/api/expenses/" + expId)
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-03",
                                  "description": "Lobby spray (corrected)",
                                  "amount": 2800.00,
                                  "voucherNumber": "VCH-200",
                                  "voucherDate": "2026-12-03"
                                }
                                """.formatted(b.getId(), usedCatId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(2800.0))
                .andExpect(jsonPath("$.voucherNumber").value("VCH-200"));

        // Changing an existing expense to a DIFFERENT inactive category is rejected (400)
        mvc.perform(put("/api/expenses/" + expId)
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "categoryId": %d,
                                  "expenseDate": "2026-12-03",
                                  "description": "Switch inactive",
                                  "amount": 2800.00
                                }
                                """.formatted(b.getId(), otherInactiveId)))
                .andExpect(status().isBadRequest());

        // Unused custom category CAN be deleted (204)
        mvc.perform(delete("/api/expenses/categories/" + otherInactiveId).header("Authorization", tok))
                .andExpect(status().isNoContent());
    }

    @Test
    void budgetCalculationsPeriodSeparationWarningsAndEdgeCases() throws Exception {
        Manager mgr = account(new Manager(), "r7-calc-mgr", "MANAGER");
        Building b = building("R7 Calc Tower", mgr);
        String tok = bearer(mgr);

        Map<String, Long> cats = categoryMap(tok, b.getId());
        long cleaningId = cats.get("Cleaning");
        long securityId = cats.get("Security Payroll");
        long fuelId = cats.get("Generator Fuel");
        long liftId = cats.get("Elevator Maintenance");
        long repairsId = cats.get("General Repairs");

        // Validation checks: negative allocation, zero/negative expense, invalid period
        mvc.perform(post("/api/expenses/allocations")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":-10.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/expenses/allocations")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"ANNUAL","budgetYear":2026,"budgetMonth":12,"allocatedAmount":1000.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/expenses")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-12-01","description":"Zero","amount":0.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isBadRequest());

        // Monthly allocations for Dec 2026:
        // - Cleaning: 0.00 (explicit zero with spend 10,000 -> OVER_BUDGET)
        // - Security Payroll: 100,000.00 (unused -> 0 spend, WITHIN_BUDGET)
        // - Fuel: 100,000.00 (spend 115,000 -> OVER_BUDGET by 15,000)
        // - Elevator: 0.00 (explicit zero with 0 spend -> WITHIN_BUDGET, utilization null)
        // - General Repairs: NO monthly allocation, but has an ANNUAL allocation + Dec spend 5,000 -> NO_MONTHLY_ALLOCATION
        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":0.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isCreated());
        // Duplicate monthly allocation rejected (409)
        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":500.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":100000.00}
                                """.formatted(b.getId(), securityId)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":100000.00}
                                """.formatted(b.getId(), fuelId)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":12,"allocatedAmount":0.00}
                                """.formatted(b.getId(), liftId)))
                .andExpect(status().isCreated());

        // Annual allocation for General Repairs (must NOT count in Dec monthly view, nor suppress NO_MONTHLY_ALLOCATION)
        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"ANNUAL","budgetYear":2026,"allocatedAmount":60000.00}
                                """.formatted(b.getId(), repairsId)))
                .andExpect(status().isCreated());
        // Duplicate annual allocation rejected (409)
        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"ANNUAL","budgetYear":2026,"allocatedAmount":70000.00}
                                """.formatted(b.getId(), repairsId)))
                .andExpect(status().isConflict());

        // Record expenses in Dec 2026
        mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-12-10","description":"Deep clean","amount":10000.00}
                                """.formatted(b.getId(), cleaningId)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-12-11","description":"Generator diesel","amount":115000.00}
                                """.formatted(b.getId(), fuelId)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-12-12","description":"Pipe fix","amount":5000.00}
                                """.formatted(b.getId(), repairsId)))
                .andExpect(status().isCreated());

        // Also record a Nov 2026 expense to confirm monthly view isolates Dec vs annual view includes full year
        mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-11-15","description":"Nov pipe fix","amount":12000.00}
                                """.formatted(b.getId(), repairsId)))
                .andExpect(status().isCreated());

        // Verify MONTHLY overview (Dec 2026):
        // Total allocated = 200,000 (Security 100k + Fuel 100k + Cleaning 0 + Lift 0; Annual Repairs 60k NOT included)
        // Total actual = 10,000 + 115,000 + 5,000 = 130,000 (below total allocated 200,000!)
        // Over-budget categories: Cleaning (overspent 10k, util null) + Fuel (overspent 15k, util 115%) => count = 2
        // Missing-allocation categories: General Repairs (NO_MONTHLY_ALLOCATION, allocated null, remaining null, util null) => count = 1
        // Total allocated overspending = 10,000 + 15,000 = 25,000 (does NOT include Repairs 5,000)
        MvcResult monthlyRes = mvc.perform(get("/api/expenses/overview")
                        .param("buildingId", String.valueOf(b.getId()))
                        .param("period", "MONTHLY")
                        .param("year", "2026")
                        .param("month", "12")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodType").value("MONTHLY"))
                .andExpect(jsonPath("$.totalAllocatedBudget").value(200000.0))
                .andExpect(jsonPath("$.totalActualExpenditure").value(130000.0))
                .andExpect(jsonPath("$.totalRemainingBudget").value(70000.0))
                .andExpect(jsonPath("$.overallUtilizationPercent").value(65.0))
                .andExpect(jsonPath("$.totalAllocatedOverspending").value(25000.0))
                .andExpect(jsonPath("$.overBudgetCategoriesCount").value(2))
                .andExpect(jsonPath("$.missingAllocationCategoriesCount").value(1))
                .andExpect(jsonPath("$.hasWarnings").value(true))
                .andReturn();

        JsonNode monthlyJson = json.readTree(monthlyRes.getResponse().getContentAsString());
        Map<String, JsonNode> byName = new HashMap<>();
        for (JsonNode c : monthlyJson.get("categorySummaries")) {
            byName.put(c.get("categoryName").asText(), c);
        }

        // Case 2: Cleaning explicit 0.00 + spend 10,000
        JsonNode cleaning = byName.get("Cleaning");
        assertTrue(cleaning.get("hasAllocation").asBoolean());
        assertEquals(0.0, cleaning.get("allocatedAmount").asDouble());
        assertEquals(10000.0, cleaning.get("actualExpenditure").asDouble());
        assertEquals(-10000.0, cleaning.get("remainingBudget").asDouble());
        assertTrue(cleaning.get("utilizationPercent").isNull());
        assertTrue(cleaning.get("overBudget").asBoolean());
        assertEquals(10000.0, cleaning.get("overspendingAmount").asDouble());
        assertEquals("OVER_BUDGET", cleaning.get("warningType").asText());

        // Case 3: Elevator Maintenance explicit 0.00 + 0 spend
        JsonNode lift = byName.get("Elevator Maintenance");
        assertTrue(lift.get("hasAllocation").asBoolean());
        assertEquals(0.0, lift.get("allocatedAmount").asDouble());
        assertEquals(0.0, lift.get("actualExpenditure").asDouble());
        assertEquals(0.0, lift.get("remainingBudget").asDouble());
        assertTrue(lift.get("utilizationPercent").isNull());
        assertFalse(lift.get("overBudget").asBoolean());
        assertEquals("WITHIN_BUDGET", lift.get("warningType").asText());

        // Case 4: Fuel positive allocation overspending (100k vs 115k)
        JsonNode fuel = byName.get("Generator Fuel");
        assertTrue(fuel.get("overBudget").asBoolean());
        assertEquals(15000.0, fuel.get("overspendingAmount").asDouble());
        assertEquals(115.0, fuel.get("utilizationPercent").asDouble());
        assertEquals("OVER_BUDGET", fuel.get("warningType").asText());

        // Case 1: General Repairs missing monthly allocation -> allocated/remaining/utilization ALL null, overBudget false
        JsonNode repairs = byName.get("General Repairs");
        assertFalse(repairs.get("hasAllocation").asBoolean());
        assertTrue(repairs.get("allocatedAmount").isNull());
        assertTrue(repairs.get("remainingBudget").isNull());
        assertTrue(repairs.get("utilizationPercent").isNull());
        assertFalse(repairs.get("overBudget").asBoolean());
        assertEquals(0.0, repairs.get("overspendingAmount").asDouble());
        assertEquals("NO_MONTHLY_ALLOCATION", repairs.get("warningType").asText());

        // Verify ANNUAL overview (2026):
        // Annual allocations = 60,000 (General Repairs only; monthly allocations NOT double-counted)
        // Annual actual = 10,000 + 115,000 + 5,000 + 12,000 = 142,000
        // Cleaning & Fuel have NO_ANNUAL_ALLOCATION (count = 2)
        // General Repairs has 60k allocated vs 17k actual (WITHIN_BUDGET)
        mvc.perform(get("/api/expenses/overview")
                        .param("buildingId", String.valueOf(b.getId()))
                        .param("period", "ANNUAL")
                        .param("year", "2026")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodType").value("ANNUAL"))
                .andExpect(jsonPath("$.totalAllocatedBudget").value(60000.0))
                .andExpect(jsonPath("$.totalActualExpenditure").value(142000.0))
                .andExpect(jsonPath("$.totalRemainingBudget").value(-82000.0))
                .andExpect(jsonPath("$.overBudgetCategoriesCount").value(0))
                .andExpect(jsonPath("$.missingAllocationCategoriesCount").value(2))
                .andExpect(jsonPath("$.hasWarnings").value(true))
                .andExpect(jsonPath("$.monthlySummaries", hasSize(12)));
    }

    @Test
    void overallWarningSummaryMissingOnlyScenarioAndSqliteForeignKeyBehavior() throws Exception {
        Manager mgr = account(new Manager(), "r7-fk-mgr", "MANAGER");
        Building emptyBuilding = building("R7 Empty Tower", mgr);
        Building activeBuilding = building("R7 Active Tower", mgr);
        String tok = bearer(mgr);

        // Verify PRAGMA foreign_keys = 1 on active DataSource connection
        try (Connection c = dataSource.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }

        // Provision defaults on both buildings
        categoryMap(tok, emptyBuilding.getId());
        Map<String, Long> activeCats = categoryMap(tok, activeBuilding.getId());

        // Scenario: missing allocation (5,000) while Security Payroll has large unused allocation (100,000)
        mvc.perform(post("/api/expenses/allocations").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"periodType":"MONTHLY","budgetYear":2026,"budgetMonth":10,"allocatedAmount":100000.00}
                                """.formatted(activeBuilding.getId(), activeCats.get("Security Payroll"))))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/expenses").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"categoryId":%d,"expenseDate":"2026-10-05","description":"Door lock","amount":5000.00}
                                """.formatted(activeBuilding.getId(), activeCats.get("General Repairs"))))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/expenses/overview")
                        .param("buildingId", String.valueOf(activeBuilding.getId()))
                        .param("period", "MONTHLY")
                        .param("year", "2026")
                        .param("month", "10")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAllocatedBudget").value(100000.0))
                .andExpect(jsonPath("$.totalActualExpenditure").value(5000.0))
                .andExpect(jsonPath("$.totalRemainingBudget").value(95000.0))
                .andExpect(jsonPath("$.overBudgetCategoriesCount").value(0))
                .andExpect(jsonPath("$.missingAllocationCategoriesCount").value(1))
                .andExpect(jsonPath("$.totalAllocatedOverspending").value(0.0))
                .andExpect(jsonPath("$.hasWarnings").value(true));

        // Building with ONLY seeded categories (no allocations/expenses) CAN be deleted via ON DELETE CASCADE
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            int deleted = s.executeUpdate("DELETE FROM buildings WHERE id = " + emptyBuilding.getId());
            assertTrue(deleted >= 1);
        }
        assertFalse(buildings.existsById(emptyBuilding.getId()));
        assertTrue(categories.findByBuildingIdOrderByIsDefaultDescNameAsc(emptyBuilding.getId()).isEmpty());

        // Building WITH historical allocations/expenses CANNOT be deleted due to ON DELETE RESTRICT
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            assertThrows(SQLException.class,
                    () -> s.executeUpdate("DELETE FROM buildings WHERE id = " + activeBuilding.getId()));
        }
        assertFalse(expenses.findByBuildingIdOrderByExpenseDateDescIdDesc(activeBuilding.getId()).isEmpty());
        assertFalse(allocations.findByBuildingIdOrderByBudgetYearDescBudgetMonthDescCategoryNameAsc(activeBuilding.getId()).isEmpty());
    }
}
