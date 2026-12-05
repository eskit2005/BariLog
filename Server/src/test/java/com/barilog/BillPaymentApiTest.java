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
import org.springframework.mock.web.MockMultipartFile;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class BillPaymentApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-bill-payment-test-", ".db");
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

    private final ObjectMapper objectMapper = new ObjectMapper();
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
        b.setAddress("12 Lake Road");
        b.setTotalFloors(4);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private void unit(Building b, String unitNumber, BigDecimal sizeSqft, Resident resident) {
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
        a.setOccupancyStatus(OccupancyStatus.RENTED);
        a.setCurrentResident(resident);
        a.setIsActive(true);
        apartments.saveAndFlush(a);
    }

    private void ownedUnit(Building b, String unitNumber, BigDecimal sizeSqft, Resident tenant, Resident owner) {
        Floor f = new Floor();
        f.setBuilding(b);
        f.setFloorNumber(3);
        f.setBlockWing(unitNumber);
        f = floors.saveAndFlush(f);

        Apartment a = new Apartment();
        a.setBuilding(b);
        a.setFloor(f);
        a.setUnitNumber(unitNumber);
        a.setSizeSqft(sizeSqft);
        a.setBhkType("3 BHK");
        a.setOccupancyStatus(OccupancyStatus.RENTED);
        a.setOwner(owner);
        a.setOwnerName(owner.getName());
        a.setCurrentResident(tenant);
        a.setIsActive(true);
        apartments.saveAndFlush(a);
    }

    private void ownerOccupiedUnit(Building b, String unitNumber, BigDecimal sizeSqft, Resident owner) {
        Floor f = new Floor();
        f.setBuilding(b);
        f.setFloorNumber(4);
        f.setBlockWing(unitNumber);
        f = floors.saveAndFlush(f);

        Apartment a = new Apartment();
        a.setBuilding(b);
        a.setFloor(f);
        a.setUnitNumber(unitNumber);
        a.setSizeSqft(sizeSqft);
        a.setBhkType("2 BHK");
        a.setOccupancyStatus(OccupancyStatus.OWNER_OCCUPIED);
        a.setOwner(owner);
        a.setOwnerName(owner.getName());
        a.setCurrentResident(owner);
        a.setIsActive(true);
        apartments.saveAndFlush(a);
    }

    private String bearer(User u) {
        return "Bearer " + jwt.getAccessToken(u);
    }

    @Test
    void ownerChargeBillsOnlyTheOwnerAndTenantPaysTheirOwnBill() throws Exception {
        Manager manager = account(new Manager(), "splitManager");
        Resident owner = account(new Resident(), "splitOwner");
        Resident tenant = account(new Resident(), "splitTenant");

        Building tower = building("Riverside Court", manager);
        // The owner lives in 3B and rents 3A out to the tenant.
        ownerOccupiedUnit(tower, "3B", new BigDecimal("900.00"), owner);
        ownedUnit(tower, "3A", new BigDecimal("900.00"), tenant, owner);

        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId()
                                + ",\"name\":\"Maintenance Fee\",\"ruleType\":\"FIXED\",\"amount\":500,\"applyToVacant\":false}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId()
                                + ",\"name\":\"Owner Building Fund\",\"ruleType\":\"FIXED\",\"amount\":800,\"applyToVacant\":false,\"applyToTenant\":false,\"applyToOwner\":true}"))
                .andExpect(status().isCreated());

        MvcResult genResult = mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId() + ",\"month\":\"2027-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(2))
                .andReturn();

        long tenantChargeId = -1;
        long ownerChargeId = -1;
        for (JsonNode charge : objectMapper.readTree(genResult.getResponse().getContentAsString()).get("charges")) {
            if ("OWNER".equals(charge.get("payerType").asText())) {
                ownerChargeId = charge.get("id").asLong();
                assertEquals(0, new BigDecimal("800.00").compareTo(charge.get("totalAmount").decimalValue()));
            } else {
                tenantChargeId = charge.get("id").asLong();
                assertEquals(0, new BigDecimal("500.00").compareTo(charge.get("totalAmount").decimalValue()));
            }
        }
        assertTrue(tenantChargeId > 0 && ownerChargeId > 0);

        // The tenant sees only their own bill; the owner sees only the owner charge.
        mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(tenantChargeId));
        mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownerChargeId));

        // The tenant cannot pay the owner charge, but the owner can.
        mvc.perform(post("/api/service-charges/" + ownerChargeId + "/pay-online")
                        .header("Authorization", bearer(tenant))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/service-charges/" + tenantChargeId + "/pay-online")
                        .header("Authorization", bearer(tenant))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        mvc.perform(post("/api/service-charges/" + ownerChargeId + "/pay-online")
                        .header("Authorization", bearer(owner))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());
    }

    @Test
    void ownerPaysOnlyForTheFlatTheyLiveIn() throws Exception {
        Manager manager = account(new Manager(), "bothManager");
        Resident owner = account(new Resident(), "bothOwner");
        Resident tenant = account(new Resident(), "bothTenant");

        Building tower = building("Maple Court", manager);
        // The owner lives in 5A and rents 5B out to the tenant.
        ownerOccupiedUnit(tower, "5A", new BigDecimal("1000.00"), owner);
        ownedUnit(tower, "5B", new BigDecimal("1000.00"), tenant, owner);

        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId()
                                + ",\"name\":\"Rent\",\"ruleType\":\"FIXED\",\"amount\":1500,\"applyToVacant\":false}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId()
                                + ",\"name\":\"Maintenance fee\",\"ruleType\":\"FIXED\",\"amount\":100,\"applyToVacant\":false,\"applyToOwner\":true}"))
                .andExpect(status().isCreated());

        MvcResult genResult = mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId() + ",\"month\":\"2027-03\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(2))
                .andReturn();

        long tenantBillId = -1;
        long ownerBillId = -1;
        for (JsonNode charge : objectMapper.readTree(genResult.getResponse().getContentAsString()).get("charges")) {
            BigDecimal total = charge.get("totalAmount").decimalValue();
            if ("OWNER".equals(charge.get("payerType").asText())) {
                ownerBillId = charge.get("id").asLong();
                assertEquals(0, new BigDecimal("100.00").compareTo(total));
            } else {
                tenantBillId = charge.get("id").asLong();
                assertEquals(0, new BigDecimal("1600.00").compareTo(total));
            }
        }
        assertTrue(tenantBillId > 0 && ownerBillId > 0);

        // The tenant pays their own bill, the owner pays theirs, with no intervention.
        mvc.perform(post("/api/service-charges/" + tenantBillId + "/pay-online")
                        .header("Authorization", bearer(tenant))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());
        mvc.perform(post("/api/service-charges/" + ownerBillId + "/pay-online")
                        .header("Authorization", bearer(owner))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());

        // Neither of them can pay the other's bill.
        mvc.perform(post("/api/service-charges/" + ownerBillId + "/pay-online")
                        .header("Authorization", bearer(tenant))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlineSimulationManualSlipVerificationReceiptPdfAndIsolation() throws Exception {
        Manager managerA = account(new Manager(), "payManagerA");
        Manager managerB = account(new Manager(), "payManagerB");
        Resident alice = account(new Resident(), "payAlice");
        Resident bob = account(new Resident(), "payBob");

        Building tower = building("Emerald Heights", managerA);
        unit(tower, "1A", new BigDecimal("1000.00"), alice);
        unit(tower, "1B", new BigDecimal("1200.00"), bob);

        // Create rule & generate 2026-12 bills
        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId()
                                + ",\"name\":\"Maintenance Fee\",\"ruleType\":\"FIXED\",\"amount\":1500,\"applyToVacant\":true}"))
                .andExpect(status().isCreated());

        MvcResult genResult = mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + tower.getId() + ",\"month\":\"2026-12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(2))
                .andReturn();

        JsonNode genJson = objectMapper.readTree(genResult.getResponse().getContentAsString());
        long aliceChargeId = genJson.get("charges").get(0).get("id").asLong();
        long bobChargeId = genJson.get("charges").get(1).get("id").asLong();
        String aliceInvoice = genJson.get("charges").get(0).get("invoiceNumber").asText();
        assertTrue(aliceInvoice.startsWith("INV-202612-"));

        // 1. Bob cannot pay Alice's bill
        mvc.perform(post("/api/service-charges/" + aliceChargeId + "/pay-online")
                        .header("Authorization", bearer(bob))
                        .contentType("application/json")
                        .content("{\"paymentMethod\":\"BKASH\",\"gatewayChannel\":\"bKash Sandbox\"}"))
                .andExpect(status().isForbidden());

        // 2. Alice pays online via simulation -> immediately VERIFIED, PAID, unique receipt & PDF
        MvcResult onlineRes = mvc.perform(post("/api/service-charges/" + aliceChargeId + "/pay-online")
                        .header("Authorization", bearer(alice))
                        .contentType("application/json")
                        .content("{\"paymentMethod\":\"ONLINE_SIMULATION\",\"gatewayChannel\":\"Card / SSLCommerz Sandbox\",\"notes\":\"Dec bill\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty())
                .andReturn();

        JsonNode onlineJson = objectMapper.readTree(onlineRes.getResponse().getContentAsString());
        long alicePaymentId = onlineJson.get("id").asLong();
        String aliceReceipt = onlineJson.get("receiptNumber").asText();
        assertTrue(aliceReceipt.startsWith("RCP-202612-"));

        // Duplicate payment blocked
        mvc.perform(post("/api/service-charges/" + aliceChargeId + "/pay-online")
                        .header("Authorization", bearer(alice))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Bob cannot download Alice's PDF receipt; Alice can
        mvc.perform(get("/api/payments/" + alicePaymentId + "/receipt/pdf")
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());

        byte[] pdfBytes = mvc.perform(get("/api/payments/" + alicePaymentId + "/receipt/pdf")
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        String pdfText = new String(pdfBytes, StandardCharsets.US_ASCII);
        assertTrue(pdfText.startsWith("%PDF-1.4"));
        assertTrue(pdfText.contains(aliceReceipt));
        assertTrue(pdfText.contains(aliceInvoice));
        assertTrue(pdfText.contains("Maintenance Fee"));

        // 3. Bob uploads a manual bank slip -> PENDING_VERIFICATION
        byte[] samplePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        MockMultipartFile slipFile = new MockMultipartFile(
                "file", "bank-slip.png", "image/png", samplePng);

        MvcResult manualRes = mvc.perform(multipart("/api/service-charges/" + bobChargeId + "/manual-payment")
                        .file(slipFile)
                        .param("paymentMethod", "BANK_TRANSFER")
                        .param("transactionReference", "TXN-1001")
                        .param("notes", "Deposited at branch")
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.hasSlip").value(true))
                .andReturn();

        long firstBobPaymentId = objectMapper.readTree(manualRes.getResponse().getContentAsString()).get("id").asLong();

        // Manager B cannot access Manager A's pending verification queue or verify Bob's payment
        mvc.perform(get("/api/payments/pending")
                        .param("buildingId", tower.getId().toString())
                        .header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/payments/" + firstBobPaymentId + "/verify")
                        .header("Authorization", bearer(managerB))
                        .contentType("application/json")
                        .content("{\"approved\":true}"))
                .andExpect(status().isForbidden());

        // Manager A sees pending payment and can download slip
        mvc.perform(get("/api/payments/pending")
                        .param("buildingId", tower.getId().toString())
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(firstBobPaymentId));

        byte[] downloadedSlip = mvc.perform(get("/api/payments/" + firstBobPaymentId + "/slip")
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertArrayEquals(samplePng, downloadedSlip);

        // Manager A rejects first slip -> Bob can upload a second slip
        mvc.perform(patch("/api/payments/" + firstBobPaymentId + "/verify")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"approved\":false,\"verificationNote\":\"Image blurry\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        MockMultipartFile clearSlip = new MockMultipartFile(
                "file", "clear-slip.pdf", "application/pdf", "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII));
        MvcResult retryRes = mvc.perform(multipart("/api/service-charges/" + bobChargeId + "/manual-payment")
                        .file(clearSlip)
                        .param("paymentMethod", "BKASH")
                        .param("transactionReference", "BKH-2026")
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andReturn();
        long secondBobPaymentId = objectMapper.readTree(retryRes.getResponse().getContentAsString()).get("id").asLong();

        // Manager A approves second slip -> bill PAID, unique receipt issued
        mvc.perform(patch("/api/payments/" + secondBobPaymentId + "/verify")
                        .header("Authorization", bearer(managerA))
                        .contentType("application/json")
                        .content("{\"approved\":true,\"verificationNote\":\"Matched bank statement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());

        mvc.perform(get("/api/service-charges/" + bobChargeId + "/receipt/pdf")
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"));

        // 4. Financial Transparency Dashboard reflects both paid bills (1500 + 1500 = 3000)
        mvc.perform(get("/api/finance/transparency")
                        .param("buildingId", tower.getId().toString())
                        .param("period", "MONTHLY")
                        .param("month", "2026-12")
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.approvedServiceChargeIncome").value(3000.0))
                .andExpect(jsonPath("$.summary.collectionRatePercent").value(100.0));
    }

    @Test
    void tenantLinkedThroughResidencyPaysTheirOwnBillLikeTheOwner() throws Exception {
        Manager manager = account(new Manager(), "resManager");
        Resident owner = account(new Resident(), "resOwner");
        Resident tenant = account(new Resident(), "resTenant");

        Building building = building("Residency Court", manager);

        Floor floor = new Floor();
        floor.setBuilding(building);
        floor.setFloorNumber(2);
        floor.setBlockWing("2B");
        floor = floors.saveAndFlush(floor);

        Apartment flat = new Apartment();
        flat.setBuilding(building);
        flat.setFloor(floor);
        flat.setUnitNumber("2B");
        flat.setSizeSqft(new BigDecimal("1000.00"));
        flat.setBhkType("2 BHK");
        flat.setOccupancyStatus(OccupancyStatus.VACANT);
        flat.setOwner(owner);
        flat.setOwnerName(owner.getName());
        flat.setIsActive(true);
        flat = apartments.saveAndFlush(flat);

        // A freshly registered tenant account is not tied to a flat, so it sees no bills yet.
        mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // The manager registers the tenant profile with the tenant's own account email,
        // then signs a tenancy agreement on the vacant flat.
        MvcResult profileResult = mvc.perform(post("/api/residents")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + building.getId()
                                + ",\"name\":\"" + tenant.getName() + "\""
                                + ",\"email\":\"" + tenant.getEmail() + "\""
                                + ",\"phoneNumber\":\"+8801700112233\""
                                + ",\"classification\":\"TENANT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.residentId").value(tenant.getId()))
                .andReturn();
        long profileId = objectMapper.readTree(profileResult.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/tenancies")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"apartmentId\":" + flat.getId()
                                + ",\"residentProfileId\":" + profileId
                                + ",\"residentClassification\":\"TENANT\""
                                + ",\"commencementDate\":\"2026-12-01\""
                                + ",\"monthlyRent\":15000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.residentId").value(tenant.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mvc.perform(post("/api/charge-rules")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + building.getId()
                                + ",\"name\":\"Maintenance Fee\",\"ruleType\":\"FIXED\",\"amount\":500,\"applyToVacant\":false}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + building.getId() + ",\"month\":\"2026-12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(1));

        MvcResult mine = mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].payerType").value("RESIDENT"))
                .andExpect(jsonPath("$[0].totalAmount").value(500.0))
                .andReturn();
        long tenantBillId = objectMapper.readTree(mine.getResponse().getContentAsString()).get(0).get("id").asLong();

        // Online payment works for the tenant, exactly like for an owner.
        mvc.perform(post("/api/service-charges/" + tenantBillId + "/pay-online")
                        .header("Authorization", bearer(tenant))
                        .contentType("application/json")
                        .content("{\"paymentMethod\":\"ONLINE_SIMULATION\",\"gatewayChannel\":\"Card / SSLCommerz Sandbox\",\"notes\":\"Tenant paid online\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());

        mvc.perform(get("/api/service-charges/" + tenantBillId + "/receipt/pdf")
                        .header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"));

        // The offline path works too: upload a slip, the manager verifies it, the bill is paid.
        mvc.perform(post("/api/service-charges/generate")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"buildingId\":" + building.getId() + ",\"month\":\"2027-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generatedCount").value(1));

        MvcResult both = mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        long januaryBillId = -1;
        for (JsonNode charge : objectMapper.readTree(both.getResponse().getContentAsString())) {
            if ("PENDING".equals(charge.get("status").asText())) {
                januaryBillId = charge.get("id").asLong();
            }
        }
        assertTrue(januaryBillId > 0);

        MockMultipartFile slip = new MockMultipartFile(
                "file", "tenant-slip.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3});
        MvcResult slipResult = mvc.perform(multipart("/api/service-charges/" + januaryBillId + "/manual-payment")
                        .file(slip)
                        .param("paymentMethod", "BKASH")
                        .param("transactionReference", "TENANT-BKASH-1")
                        .header("Authorization", bearer(tenant)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andReturn();
        long slipPaymentId = objectMapper.readTree(slipResult.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(patch("/api/payments/" + slipPaymentId + "/verify")
                        .header("Authorization", bearer(manager))
                        .contentType("application/json")
                        .content("{\"approved\":true,\"verificationNote\":\"Matched bank statement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());

        mvc.perform(get("/api/service-charges/" + januaryBillId + "/receipt/pdf")
                        .header("Authorization", bearer(tenant)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"));

        // The owner has no owner-flagged rule here, so they have no bill and cannot pay the tenant's.
        mvc.perform(get("/api/service-charges/my").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/service-charges/" + januaryBillId + "/pay-online")
                        .header("Authorization", bearer(owner))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isForbidden());
    }
}
