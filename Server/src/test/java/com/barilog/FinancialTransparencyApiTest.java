package com.barilog;

import com.barilog.entities.*;
import com.barilog.repositories.*;
import com.barilog.services.JwtService;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class FinancialTransparencyApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-transparency-test-", ".db");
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
    @Autowired ServiceChargeRepository serviceCharges;
    @Autowired FinancialRecordRepository financialRecords;
    @Autowired JwtService jwt;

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
        b.setAddress("Transparency Road");
        b.setTotalFloors(4);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private Apartment unit(Building b, String unitNumber, OccupancyStatus status, Resident resident) {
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
        a.setOccupancyStatus(status);
        a.setCurrentResident(resident);
        a.setIsActive(true);
        return apartments.saveAndFlush(a);
    }

    private void charge(Apartment apt, LocalDate month, String amount, ServiceChargeStatus status) {
        ServiceCharge sc = new ServiceCharge();
        sc.setApartment(apt);
        sc.setBillingMonth(month);
        sc.setTotalAmount(new BigDecimal(amount));
        sc.setStatus(status);
        sc.setGeneratedAt(Instant.now());
        serviceCharges.saveAndFlush(sc);
    }

    @Test
    void transparencyDashboardIsolationExportsAndPermissions() throws Exception {
        Manager managerA = account(new Manager(), "mgrA");
        Manager managerB = account(new Manager(), "mgrB");
        Resident resA1 = account(new Resident(), "resA1");
        Resident resA2 = account(new Resident(), "resA2");
        Resident resB1 = account(new Resident(), "resB1");

        Building buildingA = building("Transparency Tower A", managerA);
        Building buildingB = building("Transparency Tower B", managerB);

        Apartment aptA1 = unit(buildingA, "1A", OccupancyStatus.RENTED, resA1);
        Apartment aptA2 = unit(buildingA, "1B", OccupancyStatus.OWNER_OCCUPIED, resA2);
        unit(buildingB, "2A", OccupancyStatus.RENTED, resB1);

        LocalDate dec2026 = LocalDate.of(2026, 12, 1);
        charge(aptA1, dec2026, "3000.00", ServiceChargeStatus.PAID);
        charge(aptA2, dec2026, "3500.00", ServiceChargeStatus.PENDING);

        String mgrAToken = jwt.getAccessToken(managerA);
        String mgrBToken = jwt.getAccessToken(managerB);
        String resA1Token = jwt.getAccessToken(resA1);
        String resA2Token = jwt.getAccessToken(resA2);
        String resB1Token = jwt.getAccessToken(resB1);

        // Manager A updates reserve funds
        mvc.perform(put("/api/finance/transparency/reserves")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "sinkingFundBalance": 250000.00,
                                  "reserveFundBalance": 80000.00,
                                  "monthlySinkingContribution": 15000.00,
                                  "notes": "Q4 audited reserve"
                                }
                                """.formatted(buildingA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReserves").value(330000.0));

        // Manager A creates an approved expense and an approved other income
        mvc.perform(post("/api/finance/transparency/records")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "entryType": "EXPENSE",
                                  "category": "Generator Fuel",
                                  "title": "Diesel refill for backup generator",
                                  "vendorOrSource": "Padma Oil",
                                  "amount": 1800.00,
                                  "entryDate": "2026-12-05",
                                  "notes": "Invoice #104"
                                }
                                """.formatted(buildingA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        mvc.perform(post("/api/finance/transparency/records")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "entryType": "INCOME",
                                  "category": "Parking Fee",
                                  "title": "Guest parking allocation",
                                  "vendorOrSource": "Building Gate",
                                  "amount": 500.00,
                                  "entryDate": "2026-12-10"
                                }
                                """.formatted(buildingA.getId())))
                .andExpect(status().isCreated());

        // Add an unapproved (PENDING) expense directly in DB — must NOT appear in resident summary
        FinancialRecord pendingRecord = new FinancialRecord();
        pendingRecord.setBuilding(buildingA);
        pendingRecord.setEntryType(FinancialEntryType.EXPENSE);
        pendingRecord.setApprovalStatus(FinancialApprovalStatus.PENDING);
        pendingRecord.setCategory("Repairs");
        pendingRecord.setTitle("Unapproved draft quote");
        pendingRecord.setAmount(new BigDecimal("9999.00"));
        pendingRecord.setEntryDate(LocalDate.of(2026, 12, 12));
        pendingRecord.setRecordMonth(dec2026);
        financialRecords.saveAndFlush(pendingRecord);

        // Resident A2 reads monthly dashboard: sees approved income (3000 + 500 = 3500),
        // approved expense (1800), net (1700), reserves (330000), and own pending (3500)
        // without seeing aptA1/resA1's identity
        mvc.perform(get("/api/finance/transparency")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .param("period", "MONTHLY")
                        .param("month", "2026-12")
                        .header("Authorization", "Bearer " + resA2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buildingName").value("Transparency Tower A"))
                .andExpect(jsonPath("$.summary.approvedServiceChargeIncome").value(3000.0))
                .andExpect(jsonPath("$.summary.approvedOtherIncome").value(500.0))
                .andExpect(jsonPath("$.summary.totalApprovedIncome").value(3500.0))
                .andExpect(jsonPath("$.summary.totalApprovedExpense").value(1800.0))
                .andExpect(jsonPath("$.summary.netBalance").value(1700.0))
                .andExpect(jsonPath("$.reserveFunds.sinkingFundBalance").value(250000.0))
                .andExpect(jsonPath("$.outstandingDues.totalOutstandingAmount").value(3500.0))
                .andExpect(jsonPath("$.outstandingDues.pendingUnitsCount").value(1))
                .andExpect(jsonPath("$.outstandingDues.currentUserOutstandingAmount").value(3500.0))
                .andExpect(jsonPath("$.monthlyComparisons", hasSize(6)))
                .andExpect(jsonPath("$.approvedRecords", hasSize(2)));

        // Annual view returns 12 monthly points
        mvc.perform(get("/api/finance/transparency")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .param("period", "ANNUAL")
                        .param("year", "2026")
                        .header("Authorization", "Bearer " + resA1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("ANNUAL"))
                .andExpect(jsonPath("$.monthlyComparisons", hasSize(12)))
                .andExpect(jsonPath("$.outstandingDues.currentUserOutstandingAmount").value(0.0));

        // Resident cannot write records or update reserves
        mvc.perform(post("/api/finance/transparency/records")
                        .header("Authorization", "Bearer " + resA1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "entryType": "EXPENSE",
                                  "category": "Other",
                                  "title": "Unauthorized",
                                  "amount": 100.00,
                                  "entryDate": "2026-12-05"
                                }
                                """.formatted(buildingA.getId())))
                .andExpect(status().isForbidden());

        // Cross-building isolation: Resident B1 and Manager B cannot access Building A
        mvc.perform(get("/api/finance/transparency")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", "Bearer " + resB1Token))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/finance/transparency")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", "Bearer " + mgrBToken))
                .andExpect(status().isForbidden());

        // CSV Export
        MvcResult csvRes = mvc.perform(get("/api/finance/transparency/export/csv")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .param("period", "MONTHLY")
                        .param("month", "2026-12")
                        .header("Authorization", "Bearer " + resA1Token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andReturn();
        String csvText = new String(csvRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(csvText.contains("Transparency Tower A"));
        assertTrue(csvText.contains("Diesel refill for backup generator"));

        // PDF Export
        MvcResult pdfRes = mvc.perform(get("/api/finance/transparency/export/pdf")
                        .param("buildingId", String.valueOf(buildingA.getId()))
                        .param("period", "ANNUAL")
                        .param("year", "2026")
                        .header("Authorization", "Bearer " + resA1Token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString(".pdf")))
                .andReturn();
        String pdfText = new String(pdfRes.getResponse().getContentAsByteArray(), StandardCharsets.US_ASCII);
        assertTrue(pdfText.startsWith("%PDF-1.4"));
        assertTrue(pdfText.trim().endsWith("%%EOF"));
    }
}
