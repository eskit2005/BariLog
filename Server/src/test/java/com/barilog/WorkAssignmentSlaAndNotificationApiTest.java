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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class WorkAssignmentSlaAndNotificationApiTest {

    static Path database;

    static {
        try {
            database = Files.createTempFile("barilog-sla-notif-test-", ".db");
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
    @Autowired MaintenanceTicketRepository tickets;
    @Autowired ServiceChargeRepository serviceCharges;
    @Autowired NotificationRepository notifications;
    @Autowired NotificationPreferenceRepository preferences;
    @Autowired JwtService jwt;

    MockMvc mvc;
    Manager managerA;
    Manager managerB;
    Resident residentA;
    Staff staffA;
    Building buildingA;
    Apartment aptA;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        notifications.deleteAll();
        preferences.deleteAll();
        tickets.deleteAll();
        serviceCharges.deleteAll();
        apartments.deleteAll();
        floors.deleteAll();
        buildings.deleteAll();
        users.deleteAll();

        managerA = new Manager();
        managerA.setName("Manager A");
        managerA.setEmail("managera@test.com");
        managerA.setPassword("pass");
        managerA.setRole("MANAGER");
        managerA = users.save(managerA);

        managerB = new Manager();
        managerB.setName("Manager B");
        managerB.setEmail("managerb@test.com");
        managerB.setPassword("pass");
        managerB.setRole("MANAGER");
        managerB = users.save(managerB);

        residentA = new Resident();
        residentA.setName("Resident A");
        residentA.setEmail("residenta@test.com");
        residentA.setPassword("pass");
        residentA.setRole("RESIDENT");
        residentA = users.save(residentA);

        staffA = new Staff();
        staffA.setName("Staff A");
        staffA.setEmail("staffa@test.com");
        staffA.setPassword("pass");
        staffA.setRole("STAFF");
        staffA.setSpecialization("Plumbing");
        staffA = users.save(staffA);

        buildingA = new Building();
        buildingA.setName("Building A");
        buildingA.setAddress("123 Main St");
        buildingA.setTotalFloors(5);
        buildingA.setManager(managerA);
        buildingA = buildings.save(buildingA);

        Floor floor1 = new Floor();
        floor1.setBuilding(buildingA);
        floor1.setFloorNumber(1);
        floor1 = floors.save(floor1);

        aptA = new Apartment();
        aptA.setBuilding(buildingA);
        aptA.setFloor(floor1);
        aptA.setUnitNumber("1A");
        aptA.setBhkType("2 BHK");
        aptA.setSizeSqft(new BigDecimal("1100.00"));
        aptA.setOccupancyStatus(OccupancyStatus.RENTED);
        aptA.setCurrentResident(residentA);
        aptA = apartments.save(aptA);
    }

    @Test
    void feature10_slaAssignmentOverdueAndEscalationLifecycle() throws Exception {
        String resToken = jwt.getAccessToken(residentA);
        String mgrAToken = jwt.getAccessToken(managerA);
        String mgrBToken = jwt.getAccessToken(managerB);
        String staffToken = jwt.getAccessToken(staffA);

        // 1. Resident creates EMERGENCY ticket -> gets default SLA deadline
        mvc.perform(post("/api/maintenance/tickets")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "PLUMBING",
                                  "locationType": "FLAT",
                                  "priority": "EMERGENCY",
                                  "description": "Burst pipe in bathroom"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slaDeadline", notNullValue()))
                .andExpect(jsonPath("$.escalated", is(false)))
                .andExpect(jsonPath("$.overdue", is(false)));

        MaintenanceTicket ticket = tickets.findAll().get(0);

        // 2. Manager A assigns staff with a past SLA deadline to test overdue + auto-escalation
        Instant pastDeadline = Instant.now().minus(2, ChronoUnit.HOURS);
        mvc.perform(patch("/api/maintenance/tickets/" + ticket.getId() + "/status")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "status": "ASSIGNED",
                                  "assignedToUserId": %d,
                                  "slaDeadline": "%s"
                                }
                                """, staffA.getId(), pastDeadline.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ASSIGNED")))
                .andExpect(jsonPath("$.assignedAt", notNullValue()))
                .andExpect(jsonPath("$.overdue", is(true)));

        // Staff A should have received an assignment notification
        mvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", is(1)))
                .andExpect(jsonPath("$.notifications[0].category", is("UNRESOLVED_COMPLAINT")));

        // 3. Cross-building Manager B cannot escalate Manager A's ticket
        mvc.perform(post("/api/maintenance/tickets/" + ticket.getId() + "/escalate")
                        .header("Authorization", "Bearer " + mgrBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        // 4. Auto-escalate overdue emergency tickets
        mvc.perform(post("/api/maintenance/tickets/escalate-overdue")
                        .header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.escalated", is(1)));

        mvc.perform(get("/api/maintenance/tickets?escalatedOnly=true")
                        .header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].escalated", is(true)))
                .andExpect(jsonPath("$[0].escalationLevel", is(1)));
    }

    @Test
    void feature18_smartRemindersPreferencesAndIsolation() throws Exception {
        String resToken = jwt.getAccessToken(residentA);
        String mgrAToken = jwt.getAccessToken(managerA);

        ServiceCharge charge = new ServiceCharge();
        charge.setApartment(aptA);
        charge.setBillingMonth(LocalDate.now().withDayOfMonth(1));
        charge.setTotalAmount(new BigDecimal("4500.00"));
        charge.setPayerType(ChargePayer.RESIDENT);
        charge.setStatus(ServiceChargeStatus.PENDING);
        charge.setGeneratedAt(Instant.now());
        serviceCharges.save(charge);

        // 1. Check smart reminders -> generates unpaid bill reminder for Resident A
        mvc.perform(post("/api/notifications/check-reminders")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated", greaterThanOrEqualTo(1)));

        // Re-running on same day deduplicates unpaid bill reminder
        mvc.perform(post("/api/notifications/check-reminders")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated", is(0)));

        // Resident A sees unread notification
        mvc.perform(get("/api/notifications?unreadOnly=true")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount", is(1)))
                .andExpect(jsonPath("$.notifications[0].category", is("UNPAID_BILL")));

        Long notifId = notifications.findByUserIdOrderByCreatedAtDescIdDesc(residentA.getId()).get(0).getId();

        // Another user cannot mark Resident A's notification read
        mvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // Resident A marks it read
        mvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read", is(true)));

        // Preferences update: disable unpaidBills
        mvc.perform(put("/api/notifications/preferences")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unpaidBills": false,
                                  "upcomingMaintenance": true,
                                  "bookingConfirmations": true,
                                  "visitorArrivals": true,
                                  "unresolvedComplaints": true,
                                  "emailDigest": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidBills", is(false)))
                .andExpect(jsonPath("$.emailDigest", is(true)));
    }
}
