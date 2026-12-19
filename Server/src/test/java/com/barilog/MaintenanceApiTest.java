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

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class MaintenanceApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-maintenance-test-", ".db");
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
        u.setEmail(name + "@mainttest.local");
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
        b.setAddress("Maintenance Test Road");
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

    private String ticketBody(String category, String locationType, Long buildingId, String details,
                              String priority, String description) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"category\":\"").append(category).append("\",");
        sb.append("\"locationType\":\"").append(locationType).append("\",");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        if (details != null) sb.append("\"locationDetails\":\"").append(details).append("\",");
        sb.append("\"priority\":\"").append(priority).append("\",");
        sb.append("\"description\":\"").append(description).append("\"}");
        return sb.toString();
    }

    @Test
    void ticketLifecyclePhotosAndRoleViews() throws Exception {
        Manager manager = account(new Manager(), "maint-mgr");
        Resident resident = account(new Resident(), "maint-res");
        Resident otherResident = account(new Resident(), "maint-other");
        Staff staff = account(new Staff(), "maint-staff");
        Staff otherStaff = account(new Staff(), "maint-staff2");
        SecurityStaff guard = account(new SecurityStaff(), "maint-guard");

        Building tower = building("Maintenance Tower", manager);
        Apartment flatA = flat(tower, "1A", resident);
        flat(tower, "1B", otherResident);

        // Only residents can raise a ticket
        mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PLUMBING", "FLAT", null, null, "HIGH", "Sink is leaking")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());

        // Validation
        mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PLUMBING", "FLAT", null, null, "HIGH", "   ")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PESTS", "COMMON_AREA", tower.getId(), "  ", "MEDIUM", "Ants in corridor")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PESTS", "COMMON_AREA", null, "3rd-floor corridor", "MEDIUM", "Ants in corridor")))
                .andExpect(status().isBadRequest());

        // Resident raises a flat ticket: flat is taken from their current residency
        MvcResult flatResult = mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PLUMBING", "FLAT", null, "Kitchen sink", "HIGH", "Sink is leaking under the cabinet")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.unitNumber").value("1A"))
                .andExpect(jsonPath("$.apartmentId").value(flatA.getId()))
                .andExpect(jsonPath("$.buildingId").value(tower.getId()))
                .andExpect(jsonPath("$.category").value("PLUMBING"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.raisedByName").value("maint-res"))
                .andExpect(jsonPath("$.photos", hasSize(0)))
                .andReturn();
        long flatTicketId = json.readTree(flatResult.getResponse().getContentAsString()).get("id").asLong();

        // Resident raises a common-area ticket with building and location detail
        MvcResult commonResult = mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("ELECTRICAL", "COMMON_AREA", tower.getId(), "3rd-floor corridor", "EMERGENCY", "Corridor light is sparking")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.locationType").value("COMMON_AREA"))
                .andExpect(jsonPath("$.locationDetails").value("3rd-floor corridor"))
                .andExpect(jsonPath("$.unitNumber").isEmpty())
                .andReturn();
        long commonTicketId = json.readTree(commonResult.getResponse().getContentAsString()).get("id").asLong();

        // Residents see only their own tickets; managers see all in their buildings
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Staff options: only managers/admins can list them
        mvc.perform(get("/api/maintenance/staff").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/maintenance/staff").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("maint-staff")));

        // Lifecycle: OPEN -> ASSIGNED (manager) -> IN_PROGRESS (staff) -> RESOLVED (staff)
        // -> REOPENED (resident) -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED (resident)
        // -> REOPENED (resident)
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ASSIGNED\"}"))
                .andExpect(status().isBadRequest());
        // Cannot assign to a resident account
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + resident.getId() + "}"))
                .andExpect(status().isBadRequest());
        // Cannot skip ASSIGNED
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + staff.getId() + ",\"note\":\"Please check the kitchen sink\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedToName").value("maint-staff"))
                .andExpect(jsonPath("$.statusNote").value("Please check the kitchen sink"));

        // Unassigned staff cannot view or update the ticket
        mvc.perform(get("/api/maintenance/tickets/" + flatTicketId).header("Authorization", bearer(otherStaff)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(otherStaff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());

        // Assigned staff sees the ticket and starts work
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(flatTicketId));
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        // Resident cannot mark resolved on their own
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\",\"note\":\"Pipe replaced\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());

        // Resident reopens the resolved ticket
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REOPENED\",\"note\":\"Still leaking\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REOPENED"))
                .andExpect(jsonPath("$.reopenedCount").value(1))
                .andExpect(jsonPath("$.resolvedAt").isEmpty());

        // Reopened ticket goes round the lifecycle again and the resident closes it
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + staff.getId() + "}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedByName").value("maint-res"));
        mvc.perform(patch("/api/maintenance/tickets/" + flatTicketId + "/status").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REOPENED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REOPENED"))
                .andExpect(jsonPath("$.reopenedCount").value(2));

        // Photos: only the raising resident, assigned staff or manager can upload/view
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        MockMultipartFile photo = new MockMultipartFile("file", "leak.png", "image/png", png);
        mvc.perform(multipart("/api/maintenance/tickets/" + flatTicketId + "/photos").file(photo)
                        .header("Authorization", bearer(otherResident)))
                .andExpect(status().isForbidden());
        MvcResult photoResult = mvc.perform(multipart("/api/maintenance/tickets/" + flatTicketId + "/photos").file(photo)
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("leak.png"))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.uploadedByName").value("maint-res"))
                .andReturn();
        long photoId = json.readTree(photoResult.getResponse().getContentAsString()).get("id").asLong();

        // Unsupported type is rejected
        MockMultipartFile textFile = new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes());
        mvc.perform(multipart("/api/maintenance/tickets/" + flatTicketId + "/photos").file(textFile)
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isBadRequest());

        byte[] stored = mvc.perform(get("/api/maintenance/tickets/" + flatTicketId + "/photos/" + photoId)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(stored[0] == (byte) 0x89 && stored[1] == 'P', "stored photo bytes must match the upload");

        mvc.perform(get("/api/maintenance/tickets/" + flatTicketId + "/photos/" + photoId)
                        .header("Authorization", bearer(otherResident)))
                .andExpect(status().isForbidden());

        // Ticket response includes the photo metadata
        mvc.perform(get("/api/maintenance/tickets/" + flatTicketId).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(1)))
                .andExpect(jsonPath("$.photos[0].fileName").value("leak.png"));
    }

    @Test
    void crossBuildingIsolationAndEmptyStates() throws Exception {
        Manager managerA = account(new Manager(), "maint-mgrA");
        Manager managerB = account(new Manager(), "maint-mgrB");
        Resident residentA = account(new Resident(), "maint-resA");
        Staff staffA = account(new Staff(), "maint-staffA");

        Building towerA = building("Maint Tower A", managerA);
        Building towerB = building("Maint Tower B", managerB);
        flat(towerA, "2A", residentA);

        // Resident A cannot raise a common-area ticket for Tower B
        mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(residentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("ELEVATOR", "COMMON_AREA", towerB.getId(), "Lobby", "HIGH", "Lift is stuck")))
                .andExpect(status().isForbidden());

        // Resident A raises a valid ticket in Tower A
        MvcResult created = mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(residentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("ELEVATOR", "COMMON_AREA", towerA.getId(), "Lobby", "HIGH", "Lift is stuck")))
                .andExpect(status().isCreated())
                .andReturn();
        long ticketId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Manager B sees no tickets and cannot assign or update Tower A's ticket
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/maintenance/tickets/" + ticketId).header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/maintenance/tickets/" + ticketId + "/status").header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + staffA.getId() + "}"))
                .andExpect(status().isForbidden());

        // Manager A sees the ticket and can assign their staff
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ticketId));
        mvc.perform(patch("/api/maintenance/tickets/" + ticketId + "/status").header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + staffA.getId() + "}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(staffA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // A missing ticket returns 404
        mvc.perform(get("/api/maintenance/tickets/999999").header("Authorization", bearer(managerA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void closedTicketCanBeDeleted() throws Exception {
        Manager manager = account(new Manager(), "maint-del-mgr");
        Resident resident = account(new Resident(), "maint-del-res");
        Staff staff = account(new Staff(), "maint-del-staff");
        SecurityStaff guard = account(new SecurityStaff(), "maint-del-guard");
        Building tower = building("Delete Tower", manager);
        flat(tower, "9Z", resident);

        MvcResult created = mvc.perform(post("/api/maintenance/tickets").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketBody("PLUMBING", "FLAT", null, null, "LOW", "Tap drips")))
                .andExpect(status().isCreated())
                .andReturn();
        long id = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Only managers/admins can delete
        mvc.perform(delete("/api/maintenance/tickets/" + id).header("Authorization", bearer(resident)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/maintenance/tickets/" + id).header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/maintenance/tickets/" + id).header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());

        // Open tickets cannot be deleted
        mvc.perform(delete("/api/maintenance/tickets/" + id).header("Authorization", bearer(manager)))
                .andExpect(status().isBadRequest());

        // Move the ticket to CLOSED
        mvc.perform(patch("/api/maintenance/tickets/" + id + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ASSIGNED\",\"assignedToUserId\":" + staff.getId() + "}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + id + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + id + "/status").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/maintenance/tickets/" + id + "/status").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());

        // Add a photo to check the cascade on delete
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        MockMultipartFile photo = new MockMultipartFile("file", "tap.png", "image/png", png);
        mvc.perform(multipart("/api/maintenance/tickets/" + id + "/photos").file(photo)
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/maintenance/tickets/" + id).header("Authorization", bearer(manager)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/maintenance/tickets/" + id).header("Authorization", bearer(manager)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/maintenance/tickets").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.not(hasItem((int) id))));
    }
}
