package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ServiceChargeApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-service-charge-test-", ".db");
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

    @Autowired
    WebApplicationContext context;
    @Autowired
    UserRepository users;
    @Autowired
    BuildingRepository buildings;
    @Autowired
    FloorRepository floors;
    @Autowired
    ApartmentRepository apartments;
    @Autowired
    JwtService jwt;

    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String name) {
        u.setName(name);
        u.setEmail(name + "@example.test");
        u.setPassword("unused-test-hash");
        u.setRole(u instanceof Manager ? "MANAGER" : "RESIDENT");
        u.setPhoneNumber("+8801700112233");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("Test Road");
        b.setTotalFloors(2);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private void unit(Building b, String unitNumber, BigDecimal sizeSqft, OccupancyStatus status, Resident resident) {
        Floor f = new Floor();
        f.setBuilding(b);
        f.setFloorNumber(1);
        f.setBlockWing(unitNumber);
        f = floors.saveAndFlush(f);

        Apartment a = new Apartment();
        a.setBuilding(b);
        a.setFloor(f);
        a.setUnitNumber(unitNumber);
        a.setSizeSqft(sizeSqft);
        a.setBhkType("2 BHK");
        a.setOccupancyStatus(status);
        a.setCurrentResident(resident);
        a.setIsActive(true);
        apartments.saveAndFlush(a);
    }

    private String bearer(User u) {
        return "Bearer " + jwt.getAccessToken(u);
    }

    @Test
    void sqlitePersistenceGenerationResidentViewAndManagerIsolation() throws Exception {
        Manager managerA = account(new Manager(), "managerA");
        Manager managerB = account(new Manager(), "managerB");
        Resident alice = account(new Resident(), "alice");

        Building buildingA = building("Tower A", managerA);
        unit(buildingA, "1A", new BigDecimal("1000.00"), OccupancyStatus.RENTED, alice);
        unit(buildingA, "1B", new BigDecimal("1200.00"), OccupancyStatus.VACANT, null);

        // Manager A creates a fixed rule and a per-sqft rule on SQLite
        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"Maintenance\",\"ruleType\":\"FIXED\",\"amount\":500,\"applyToVacant\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Maintenance"));

        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"Upkeep\",\"ruleType\":\"PER_SQFT\",\"amount\":2,\"applyToVacant\":false}"))
                .andExpect(status().isCreated());

        // Manager B cannot access or mutate Manager A's building
        mvc.perform(get("/api/charge-rules")
                        .param("buildingId", buildingA.getId().toString())
                        .header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(managerB))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"month\":\"2026-12\"}"))
                .andExpect(status().isForbidden());

        // Resident cannot call manager endpoints
        mvc.perform(get("/api/service-charges")
                        .param("buildingId", buildingA.getId().toString())
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isForbidden());

        // Manager A generates bills for 2026-12 (1A = 500 + 2000 = 2500, 1B = 500)
        mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"month\":\"2026-12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(2))
                .andExpect(jsonPath("$.skippedCount").value(0))
                .andExpect(jsonPath("$.totalBilled").value(3000.0))
                .andExpect(jsonPath("$.billingMonth").value("2026-12-01"));

        // Re-running same month skips both bills
        mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"month\":\"2026-12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(0))
                .andExpect(jsonPath("$.skippedCount").value(2));

        // Manager A lists ledger
        mvc.perform(get("/api/service-charges")
                        .param("buildingId", buildingA.getId().toString())
                        .param("month", "2026-12")
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Resident Alice reads her own bills
        mvc.perform(get("/api/service-charges/my")
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].unitNumber").value("1A"))
                .andExpect(jsonPath("$[0].totalAmount").value(2500.0))
                .andExpect(jsonPath("$[0].items.length()").value(2));
    }
}
