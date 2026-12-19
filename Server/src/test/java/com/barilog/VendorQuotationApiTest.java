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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class VendorQuotationApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-r12-vendor-test-", ".db");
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
    @Autowired JwtService jwt;

    MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private <T extends User> T account(T u, String prefix, String roleName) {
        u.setName(prefix);
        u.setEmail(prefix + "@r12test.local");
        u.setPassword("unused-test-hash");
        u.setRole(roleName);
        u.setPhoneNumber("+8801722334455");
        u.setIsActive(true);
        return users.saveAndFlush(u);
    }

    private Building building(String name, User manager) {
        Building b = new Building();
        b.setName(name);
        b.setAddress("R12 Vendor Avenue");
        b.setTotalFloors(6);
        b.setManager(manager);
        return buildings.saveAndFlush(b);
    }

    private String bearer(User user) {
        return "Bearer " + jwt.getAccessToken(user);
    }

    @Test
    void vendorDirectoryQuotationComparisonAwardInvoiceAndWarrantyWorkflow() throws Exception {
        Manager mgrA = account(new Manager(), "r12-mgrA", "MANAGER");
        Building towerA = building("R12 Tower A", mgrA);
        String tok = bearer(mgrA);

        // Optional existing R11 schedule for equipment reuse on warranty
        PreventiveSchedule liftSchedule = new PreventiveSchedule();
        liftSchedule.setBuilding(towerA);
        liftSchedule.setTitle("Monthly Lift Inspection");
        liftSchedule.setEquipmentName("Passenger Lift 1");
        liftSchedule.setRecurrencePattern(RecurrencePattern.MONTHLY);
        liftSchedule.setStartDate(LocalDate.of(2026, 12, 1));
        liftSchedule.setNextDueDate(LocalDate.of(2027, 1, 1));
        liftSchedule.setIsActive(true);
        liftSchedule = schedules.saveAndFlush(liftSchedule);

        // 1. Register two vendors + validate duplicate & rating bounds
        MvcResult v1Res = mvc.perform(post("/api/vendors")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "name": "Apex Lift Services",
                                  "companyName": "Apex Engineering Ltd",
                                  "tradeSpecialty": "Elevator Maintenance",
                                  "contactPerson": "Kamal Uddin",
                                  "phoneNumber": "+8801711000111",
                                  "email": "kamal@apexlift.test",
                                  "rating": 4.8,
                                  "isApproved": true,
                                  "notes": "24/7 emergency callout"
                                }
                                """.formatted(towerA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Apex Lift Services"))
                .andExpect(jsonPath("$.rating").value(4.8))
                .andReturn();
        long vendor1Id = json.readTree(v1Res.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate vendor name rejected (409)
        mvc.perform(post("/api/vendors")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"name":"apex lift services","tradeSpecialty":"Elevator Maintenance","phoneNumber":"01700"}
                                """.formatted(towerA.getId())))
                .andExpect(status().isConflict());

        // Invalid rating rejected (400)
        mvc.perform(post("/api/vendors")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"name":"Bad Rating Co","tradeSpecialty":"Plumbing","phoneNumber":"01700","rating":5.5}
                                """.formatted(towerA.getId())))
                .andExpect(status().isBadRequest());

        MvcResult v2Res = mvc.perform(post("/api/vendors")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "name": "Metro Elevator Care",
                                  "tradeSpecialty": "Elevator Maintenance",
                                  "phoneNumber": "+8801811000222",
                                  "rating": 4.2,
                                  "isApproved": true
                                }
                                """.formatted(towerA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long vendor2Id = json.readTree(v2Res.getResponse().getContentAsString()).get("id").asLong();

        // View & edit vendor profile
        mvc.perform(get("/api/vendors/" + vendor1Id).header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactPerson").value("Kamal Uddin"));

        mvc.perform(put("/api/vendors/" + vendor1Id)
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "name": "Apex Lift Services",
                                  "companyName": "Apex Engineering Ltd",
                                  "tradeSpecialty": "Elevator Maintenance",
                                  "contactPerson": "Kamal Uddin",
                                  "phoneNumber": "+8801711000999",
                                  "rating": 4.9,
                                  "isApproved": true
                                }
                                """.formatted(towerA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+8801711000999"))
                .andExpect(jsonPath("$.rating").value(4.9));

        // 2. Create repair job and submit two quotations for comparison
        MvcResult jobRes = mvc.perform(post("/api/vendors/jobs")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "title": "Lift Traction Cable Replacement",
                                  "equipmentName": "Passenger Lift 1",
                                  "description": "Replace worn hoist ropes"
                                }
                                """.formatted(towerA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = json.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        // Invalid validity date (< quotationDate) rejected (400)
        mvc.perform(post("/api/vendors/quotations")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "repairJobId": %d,
                                  "vendorId": %d,
                                  "quotedAmount": 85000.00,
                                  "quotationDate": "2026-12-10",
                                  "validUntil": "2026-12-01"
                                }
                                """.formatted(towerA.getId(), jobId, vendor1Id)))
                .andExpect(status().isBadRequest());

        MvcResult q1Res = mvc.perform(post("/api/vendors/quotations")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "repairJobId": %d,
                                  "vendorId": %d,
                                  "quotedAmount": 92000.00,
                                  "quotationDate": "2026-12-10",
                                  "validUntil": "2026-12-31",
                                  "evaluationNotes": "Includes 1-year rope warranty"
                                }
                                """.formatted(towerA.getId(), jobId, vendor1Id)))
                .andExpect(status().isCreated())
                .andReturn();
        long q1Id = json.readTree(q1Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult q2Res = mvc.perform(post("/api/vendors/quotations")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "repairJobId": %d,
                                  "vendorId": %d,
                                  "quotedAmount": 84500.00,
                                  "quotationDate": "2026-12-11",
                                  "validUntil": "2026-12-25",
                                  "evaluationNotes": "Lower price, 6-month warranty"
                                }
                                """.formatted(towerA.getId(), jobId, vendor2Id)))
                .andExpect(status().isCreated())
                .andReturn();
        long q2Id = json.readTree(q2Res.getResponse().getContentAsString()).get("id").asLong();

        // Upload quotation PDF to q1 and reject unsupported file type
        MockMultipartFile badFile = new MockMultipartFile(
                "file", "script.exe", "application/octet-stream", "bad".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/vendors/quotations/" + q1Id + "/document")
                        .file(badFile)
                        .header("Authorization", tok))
                .andExpect(status().isBadRequest());

        MockMultipartFile quotePdf = new MockMultipartFile(
                "file", "apex-quote.pdf", "application/pdf", "%PDF-1.4 quote".getBytes(StandardCharsets.UTF_8));
        MvcResult uploadQ1Res = mvc.perform(multipart("/api/vendors/quotations/" + q1Id + "/document")
                        .file(quotePdf)
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentFileName").value("apex-quote.pdf"))
                .andReturn();
        long q1AttachmentId = json.readTree(uploadQ1Res.getResponse().getContentAsString())
                .get("documentAttachmentId").asLong();

        // Download quotation attachment
        mvc.perform(get("/api/vendors/attachments/" + q1AttachmentId + "/file")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes("%PDF-1.4 quote".getBytes(StandardCharsets.UTF_8)));

        // Compare quotations side-by-side (sorted lowest to highest)
        mvc.perform(get("/api/vendors/jobs/" + jobId + "/compare")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lowestQuotedAmount").value(84500.0))
                .andExpect(jsonPath("$.highestQuotedAmount").value(92000.0))
                .andExpect(jsonPath("$.quotations", hasSize(2)))
                .andExpect(jsonPath("$.quotations[0].vendorName").value("Metro Elevator Care"))
                .andExpect(jsonPath("$.quotations[1].vendorName").value("Apex Lift Services"));

        // 3. Award q1 -> marks q1 AWARDED, q2 REJECTED, and prevents awarding q2 afterward
        mvc.perform(post("/api/vendors/quotations/" + q1Id + "/award")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"awardedDate":"2026-12-12","awardNotes":"Longer 1-year rope warranty and 24/7 SLA"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWARDED"))
                .andExpect(jsonPath("$.awardedByName").value("r12-mgrA"))
                .andExpect(jsonPath("$.awardNotes").value("Longer 1-year rope warranty and 24/7 SLA"));

        mvc.perform(get("/api/vendors/jobs/" + jobId + "/compare").header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awardedQuotationId").value(q1Id))
                .andExpect(jsonPath("$.repairJob.status").value("AWARDED"))
                .andExpect(jsonPath("$.quotations[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.quotations[1].status").value("AWARDED"));

        // Second award attempt on same job fails with 409 Conflict
        mvc.perform(post("/api/vendors/quotations/" + q2Id + "/award")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"awardNotes\":\"Double award\"}"))
                .andExpect(status().isConflict());

        // 4. Archive Vendor Invoice + upload invoice & payment receipt documents
        MvcResult invRes = mvc.perform(post("/api/vendors/invoices")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "vendorId": %d,
                                  "repairJobId": %d,
                                  "quotationId": %d,
                                  "invoiceNumber": "INV-APEX-2026-01",
                                  "invoiceDate": "2026-12-15",
                                  "amount": 92000.00,
                                  "paymentStatus": "PAID",
                                  "paymentDate": "2026-12-16",
                                  "notes": "Paid in full after inspection"
                                }
                                """.formatted(towerA.getId(), vendor1Id, jobId, q1Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceNumber").value("INV-APEX-2026-01"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andReturn();
        long invId = json.readTree(invRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate invoice number rejected (409)
        mvc.perform(post("/api/vendors/invoices")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "vendorId": %d,
                                  "invoiceNumber": "inv-apex-2026-01",
                                  "invoiceDate": "2026-12-15",
                                  "amount": 1000.00
                                }
                                """.formatted(towerA.getId(), vendor1Id)))
                .andExpect(status().isConflict());

        MockMultipartFile invPdf = new MockMultipartFile(
                "file", "invoice.pdf", "application/pdf", "%PDF-1.4 inv".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile recPng = new MockMultipartFile(
                "file", "receipt.png", "image/png", new byte[]{1, 2, 3, 4});

        mvc.perform(multipart("/api/vendors/invoices/" + invId + "/invoice-document").file(invPdf).header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceFileName").value("invoice.pdf"));
        mvc.perform(multipart("/api/vendors/invoices/" + invId + "/receipt-document").file(recPng).header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receiptFileName").value("receipt.png"));

        // 5. Equipment Warranty Record + date check + document upload
        mvc.perform(post("/api/vendors/warranties")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "equipmentName": "Passenger Lift 1",
                                  "warrantyNumber": "WAR-BAD",
                                  "startDate": "2026-12-15",
                                  "expiryDate": "2026-12-01"
                                }
                                """.formatted(towerA.getId())))
                .andExpect(status().isBadRequest());

        MvcResult warRes = mvc.perform(post("/api/vendors/warranties")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "equipmentName": "Passenger Lift 1 Hoist Ropes",
                                  "preventiveScheduleId": %d,
                                  "vendorId": %d,
                                  "warrantyNumber": "WAR-2026-LIFT-01",
                                  "startDate": "2026-12-15",
                                  "expiryDate": "2027-12-15",
                                  "notes": "Covers rope stretch and premature wear"
                                }
                                """.formatted(towerA.getId(), liftSchedule.getId(), vendor1Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warrantyNumber").value("WAR-2026-LIFT-01"))
                .andExpect(jsonPath("$.expired").value(false))
                .andReturn();
        long warId = json.readTree(warRes.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile warPdf = new MockMultipartFile(
                "file", "warranty-cert.pdf", "application/pdf", "%PDF-1.4 war".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/vendors/warranties/" + warId + "/document").file(warPdf).header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentFileName").value("warranty-cert.pdf"));
    }

    @Test
    void roleAuthorizationAndCrossBuildingIsolationAreEnforced() throws Exception {
        Manager mgrA = account(new Manager(), "r12-iso-mgrA", "MANAGER");
        Manager mgrB = account(new Manager(), "r12-iso-mgrB", "MANAGER");
        Admin admin = account(new Admin(), "r12-iso-admin", "ADMIN");
        Resident resident = account(new Resident(), "r12-iso-res", "RESIDENT");
        Staff staff = account(new Staff(), "r12-iso-staff", "STAFF");
        SecurityStaff security = account(new SecurityStaff(), "r12-iso-sec", "SECURITY");

        Building buildingA = building("R12 Iso Building A", mgrA);
        Building buildingB = building("R12 Iso Building B", mgrB);

        MvcResult vRes = mvc.perform(post("/api/vendors")
                        .header("Authorization", bearer(mgrA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"name":"Building A Plumber","tradeSpecialty":"Plumbing","phoneNumber":"01700001"}
                                """.formatted(buildingA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long vendorAId = json.readTree(vRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult jRes = mvc.perform(post("/api/vendors/jobs")
                        .header("Authorization", bearer(mgrA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"title":"Pipe Leak Fix"}
                                """.formatted(buildingA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        long jobAId = json.readTree(jRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult qRes = mvc.perform(post("/api/vendors/quotations")
                        .header("Authorization", bearer(mgrA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buildingId":%d,"repairJobId":%d,"vendorId":%d,"quotedAmount":5000,"quotationDate":"2026-12-10"}
                                """.formatted(buildingA.getId(), jobAId, vendorAId)))
                .andExpect(status().isCreated())
                .andReturn();
        long quoteAId = json.readTree(qRes.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile qPdf = new MockMultipartFile(
                "file", "q.pdf", "application/pdf", "%PDF-1.4 q".getBytes(StandardCharsets.UTF_8));
        MvcResult qUp = mvc.perform(multipart("/api/vendors/quotations/" + quoteAId + "/document")
                        .file(qPdf)
                        .header("Authorization", bearer(mgrA)))
                .andExpect(status().isOk())
                .andReturn();
        long attAId = json.readTree(qUp.getResponse().getContentAsString()).get("documentAttachmentId").asLong();

        // ADMIN can read Building A vendors and compare quotations
        mvc.perform(get("/api/vendors").param("buildingId", String.valueOf(buildingA.getId()))
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/vendors/jobs/" + jobAId + "/compare")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());

        // RESIDENT, STAFF, and SECURITY are denied on all R12 endpoints
        for (User denied : new User[]{resident, staff, security}) {
            String tok = bearer(denied);
            mvc.perform(get("/api/vendors").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendors/" + vendorAId).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/vendors").header("Authorization", tok).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"X\",\"tradeSpecialty\":\"Plumbing\",\"phoneNumber\":\"1\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendors/jobs/" + jobAId + "/compare").header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/vendors/quotations/" + quoteAId + "/award").header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendors/invoices").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendors/warranties").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", tok))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendors/attachments/" + attAId + "/file").header("Authorization", tok))
                    .andExpect(status().isForbidden());
        }

        // Manager B cannot access or mutate Building A records or attachments
        String mgrBToken = bearer(mgrB);
        mvc.perform(get("/api/vendors").param("buildingId", String.valueOf(buildingA.getId())).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/vendors/" + vendorAId).header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/vendors/" + vendorAId).header("Authorization", mgrBToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":" + buildingA.getId() + ",\"name\":\"Tamper\",\"tradeSpecialty\":\"Plumbing\",\"phoneNumber\":\"1\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/vendors/jobs/" + jobAId + "/compare").header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/vendors/quotations/" + quoteAId + "/award").header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/vendors/attachments/" + attAId + "/file").header("Authorization", mgrBToken))
                .andExpect(status().isForbidden());

        // Cross-building entity misuse: Manager B cannot use Building A's vendor in Building B's invoice
        mvc.perform(post("/api/vendors/invoices")
                        .header("Authorization", mgrBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": %d,
                                  "vendorId": %d,
                                  "invoiceNumber": "INV-CROSS",
                                  "invoiceDate": "2026-12-10",
                                  "amount": 500.00
                                }
                                """.formatted(buildingB.getId(), vendorAId)))
                .andExpect(status().isBadRequest());
    }
}
