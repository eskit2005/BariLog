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

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class SharedFacilityApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-facility-test-", ".db");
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
        u.setEmail(name + "@facilitytest.local");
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
        b.setAddress("Facility Test Road");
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

    private String facilityBody(Long buildingId, String name, String type, int capacity,
                                double cleaningFee, boolean approval, int maxWeekend) {
        StringBuilder sb = new StringBuilder("{");
        if (buildingId != null) sb.append("\"buildingId\":").append(buildingId).append(",");
        sb.append("\"name\":\"").append(name).append("\",");
        sb.append("\"facilityType\":\"").append(type).append("\",");
        sb.append("\"description\":\"Shared space\",");
        sb.append("\"capacity\":").append(capacity).append(",");
        sb.append("\"cleaningFee\":").append(cleaningFee).append(",");
        sb.append("\"requiresApproval\":").append(approval).append(",");
        sb.append("\"maxWeekendBookingsPerMonth\":").append(maxWeekend).append("}");
        return sb.toString();
    }

    private String bookingBody(long facilityId, LocalDate date, String slot, Integer guestCount, String purpose) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"facilityId\":").append(facilityId).append(",");
        sb.append("\"bookingDate\":\"").append(date).append("\",");
        sb.append("\"slot\":\"").append(slot).append("\",");
        if (guestCount != null) sb.append("\"guestCount\":").append(guestCount).append(",");
        sb.append("\"purpose\":\"").append(purpose).append("\"}");
        return sb.toString();
    }

    private long createFacility(User manager, String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/facilities").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private LocalDate nextWeekday() {
        LocalDate d = LocalDate.now().plusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.plusDays(1);
        }
        return d;
    }

    private LocalDate firstSaturdayNextMonth() {
        LocalDate d = LocalDate.now().plusMonths(1).withDayOfMonth(1);
        while (d.getDayOfWeek() != DayOfWeek.SATURDAY) {
            d = d.plusDays(1);
        }
        return d;
    }

    @Test
    void facilityBookingLifecycleRulesAndRoles() throws Exception {
        Manager manager = account(new Manager(), "fac-mgr");
        Resident resident = account(new Resident(), "fac-res");
        Resident otherResident = account(new Resident(), "fac-other");
        SecurityStaff guard = account(new SecurityStaff(), "fac-guard");
        Staff staff = account(new Staff(), "fac-staff");

        Building tower = building("Facility Tower", manager);
        flat(tower, "1A", resident);
        flat(tower, "1B", otherResident);

        // Only managers/admins create or update facilities
        mvc.perform(post("/api/facilities").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(tower.getId(), "Rooftop Garden", "ROOFTOP_GARDEN", 20, 500, true, 1)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/facilities").header("Authorization", bearer(guard)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/facilities/bookings").header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        // Validation
        mvc.perform(post("/api/facilities").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(tower.getId(), "Bad Hall", "COMMUNITY_HALL", 0, 100, false, 1)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/facilities").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(tower.getId(), "  ", "COMMUNITY_HALL", 10, 100, false, 1)))
                .andExpect(status().isBadRequest());

        // Manager creates an approval-required facility and an instant facility
        MvcResult created = mvc.perform(post("/api/facilities").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(tower.getId(), "Community Hall", "COMMUNITY_HALL", 40, 750, true, 1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value(tower.getId()))
                .andExpect(jsonPath("$.name").value("Community Hall"))
                .andExpect(jsonPath("$.facilityType").value("COMMUNITY_HALL"))
                .andExpect(jsonPath("$.capacity").value(40))
                .andExpect(jsonPath("$.cleaningFee").value(750.0))
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.maxWeekendBookingsPerMonth").value(1))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        long hallId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        long patioId = createFacility(manager,
                facilityBody(tower.getId(), "BBQ Patio", "BBQ_PATIO", 8, 200, false, 1));

        // Residents list the building facilities
        mvc.perform(get("/api/facilities?buildingId=" + tower.getId()).header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].name", hasItem("Community Hall")));

        LocalDate weekday = nextWeekday();

        // Capacity cap is enforced
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "MORNING", 41, "Birthday party")))
                .andExpect(status().isBadRequest());

        // Past dates are rejected
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, LocalDate.now().minusDays(1), "MORNING", 10, "Birthday party")))
                .andExpect(status().isBadRequest());

        // Manager cannot create a resident booking
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "MORNING", 10, "Birthday party")))
                .andExpect(status().isForbidden());

        // Resident requests a slot on the approval-required facility
        MvcResult bookingResult = mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "MORNING", 15, "Birthday party")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.facilityId").value(hallId))
                .andExpect(jsonPath("$.facilityName").value("Community Hall"))
                .andExpect(jsonPath("$.bookedByName").value("fac-res"))
                .andExpect(jsonPath("$.bookingDate").value(weekday.toString()))
                .andExpect(jsonPath("$.slot").value("MORNING"))
                .andExpect(jsonPath("$.startTime").value("08:00"))
                .andExpect(jsonPath("$.endTime").value("12:00"))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.guestCount").value(15))
                .andExpect(jsonPath("$.cleaningFee").value(750.0))
                .andReturn();
        long bookingId = json.readTree(bookingResult.getResponse().getContentAsString()).get("id").asLong();

        // Instant-approval facility books directly as APPROVED
        MvcResult instantResult = mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(patioId, weekday, "EVENING", 4, "Family dinner")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.cleaningFee").value(200.0))
                .andReturn();
        long instantId = json.readTree(instantResult.getResponse().getContentAsString()).get("id").asLong();

        // Double booking: exact slot and overlapping FULL_DAY are rejected
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(otherResident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "MORNING", 10, "Another party")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(otherResident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "FULL_DAY", 10, "Wedding")))
                .andExpect(status().isConflict());

        // Adjacent slot is still free
        MvcResult afternoonResult = mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(otherResident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "AFTERNOON", 10, "Study group")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andReturn();
        long afternoonId = json.readTree(afternoonResult.getResponse().getContentAsString()).get("id").asLong();

        // Availability reflects booked slots and ownership
        mvc.perform(get("/api/facilities/" + hallId + "/availability?from=" + weekday + "&to=" + weekday)
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facilityId").value(hallId))
                .andExpect(jsonPath("$.days", hasSize(1)))
                .andExpect(jsonPath("$.days[0].weekend").value(false))
                .andExpect(jsonPath("$.days[0].slots", hasSize(4)))
                .andExpect(jsonPath("$.days[0].slots[0].slot").value("MORNING"))
                .andExpect(jsonPath("$.days[0].slots[0].available").value(false))
                .andExpect(jsonPath("$.days[0].slots[0].mine").value(true))
                .andExpect(jsonPath("$.days[0].slots[1].slot").value("AFTERNOON"))
                .andExpect(jsonPath("$.days[0].slots[1].available").value(false))
                .andExpect(jsonPath("$.days[0].slots[1].mine").value(false))
                .andExpect(jsonPath("$.days[0].slots[2].slot").value("EVENING"))
                .andExpect(jsonPath("$.days[0].slots[2].available").value(true));

        // Residents see only their own bookings; managers see all in their buildings
        mvc.perform(get("/api/facilities/bookings").header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/facilities/bookings").header("Authorization", bearer(otherResident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(afternoonId));
        mvc.perform(get("/api/facilities/bookings").header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        // Residents cannot approve; managers approve one and reject the other
        mvc.perform(patch("/api/facilities/bookings/" + bookingId + "/decision")
                        .header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/facilities/bookings/" + bookingId + "/decision")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/facilities/bookings/" + bookingId + "/decision")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"note\":\"Approved for Saturday setup\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decisionNote").value("Approved for Saturday setup"))
                .andExpect(jsonPath("$.decidedByName").value("fac-mgr"));
        mvc.perform(patch("/api/facilities/bookings/" + afternoonId + "/decision")
                        .header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\",\"note\":\"Maintenance work\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // A rejected booking frees the slot; cancelled bookings free it too
        MvcResult rebooked = mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, weekday, "AFTERNOON", 5, "Meeting")))
                .andExpect(status().isCreated())
                .andReturn();
        long rebookedId = json.readTree(rebooked.getResponse().getContentAsString()).get("id").asLong();

        // Another resident cannot cancel someone else's booking
        mvc.perform(patch("/api/facilities/bookings/" + rebookedId + "/cancel")
                        .header("Authorization", bearer(otherResident)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/facilities/bookings/" + rebookedId + "/cancel")
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
        mvc.perform(patch("/api/facilities/bookings/" + rebookedId + "/cancel")
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/facilities/bookings/" + rebookedId).header("Authorization", bearer(otherResident)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/facilities/bookings/" + rebookedId).header("Authorization", bearer(manager)))
                .andExpect(status().isOk());

        // Manager can cancel an approved booking, which frees the slot
        mvc.perform(patch("/api/facilities/bookings/" + instantId + "/cancel")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Weekend rule: at most 1 weekend booking per month per resident per building
        LocalDate saturday = firstSaturdayNextMonth();
        LocalDate sunday = saturday.plusDays(8);
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, saturday, "MORNING", 10, "Weekend party")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(resident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, sunday, "AFTERNOON", 10, "Second weekend party")))
                .andExpect(status().isBadRequest());
        // Another resident still has their own weekend allowance
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(otherResident))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, sunday, "AFTERNOON", 10, "Other resident party")))
                .andExpect(status().isCreated());

        // Availability calendar for the weekend dates
        mvc.perform(get("/api/facilities/" + hallId + "/availability?from=" + saturday + "&to=" + sunday)
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(9)))
                .andExpect(jsonPath("$.days[0].weekend").value(true))
                .andExpect(jsonPath("$.days[0].date").value(saturday.toString()))
                .andExpect(jsonPath("$.days[0].slots[0].available").value(false))
                .andExpect(jsonPath("$.days[0].slots[3].available").value(false))
                .andExpect(jsonPath("$.days[1].slots[0].available").value(true))
                .andExpect(jsonPath("$.days[8].date").value(sunday.toString()))
                .andExpect(jsonPath("$.days[8].slots[1].available").value(false))
                .andExpect(jsonPath("$.days[8].slots[0].available").value(true));
        // Availability range is capped at 62 days
        mvc.perform(get("/api/facilities/" + hallId + "/availability?from=" + LocalDate.now()
                        + "&to=" + LocalDate.now().plusDays(70))
                        .header("Authorization", bearer(resident)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crossBuildingIsolationAndFacilityManagement() throws Exception {
        Manager managerA = account(new Manager(), "fac-mgrA");
        Manager managerB = account(new Manager(), "fac-mgrB");
        Resident residentA = account(new Resident(), "fac-resA");
        Resident residentB = account(new Resident(), "fac-resB");

        Building towerA = building("Facility Tower A", managerA);
        Building towerB = building("Facility Tower B", managerB);
        flat(towerA, "2A", residentA);
        flat(towerB, "2B", residentB);

        long hallId = createFacility(managerA,
                facilityBody(towerA.getId(), "Tower A Hall", "COMMUNITY_HALL", 30, 1000, false, 2));

        // Resident B cannot list, view or book Tower A facilities
        mvc.perform(get("/api/facilities?buildingId=" + towerA.getId()).header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/facilities/" + hallId + "/availability?from=" + nextWeekday() + "&to=" + nextWeekday())
                        .header("Authorization", bearer(residentB)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(residentB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, nextWeekday(), "MORNING", 5, "Cross-building booking")))
                .andExpect(status().isForbidden());

        // Manager B cannot manage Tower A facilities
        mvc.perform(put("/api/facilities/" + hallId).header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(towerA.getId(), "Hijacked Hall", "COMMUNITY_HALL", 5, 0, false, 1)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/facilities/" + hallId + "/active?active=false")
                        .header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());

        // Resident A creates a booking; Manager B cannot see or decide it
        MvcResult booking = mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(residentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, nextWeekday(), "MORNING", 5, "Resident A event")))
                .andExpect(status().isCreated())
                .andReturn();
        long bookingId = json.readTree(booking.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/facilities/bookings").header("Authorization", bearer(managerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/facilities/bookings/" + bookingId).header("Authorization", bearer(managerB)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/facilities/bookings/" + bookingId + "/decision")
                        .header("Authorization", bearer(managerB))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isForbidden());

        // Manager A updates the facility
        mvc.perform(put("/api/facilities/" + hallId).header("Authorization", bearer(managerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(facilityBody(towerA.getId(), "Tower A Banquet Hall", "COMMUNITY_HALL", 50, 1200, true, 2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tower A Banquet Hall"))
                .andExpect(jsonPath("$.capacity").value(50))
                .andExpect(jsonPath("$.cleaningFee").value(1200.0))
                .andExpect(jsonPath("$.requiresApproval").value(true));

        // Deactivated facilities cannot be booked by residents and are hidden from them
        mvc.perform(patch("/api/facilities/" + hallId + "/active?active=false")
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/facilities?buildingId=" + towerA.getId()).header("Authorization", bearer(residentA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/facilities?buildingId=" + towerA.getId()).header("Authorization", bearer(managerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].active").value(false));
        mvc.perform(post("/api/facilities/bookings").header("Authorization", bearer(residentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(hallId, nextWeekday(), "EVENING", 5, "Inactive facility")))
                .andExpect(status().isBadRequest());

        // Unknown facility returns 404
        mvc.perform(get("/api/facilities/999999/availability?from=" + nextWeekday() + "&to=" + nextWeekday())
                        .header("Authorization", bearer(managerA)))
                .andExpect(status().isNotFound());
    }
}
