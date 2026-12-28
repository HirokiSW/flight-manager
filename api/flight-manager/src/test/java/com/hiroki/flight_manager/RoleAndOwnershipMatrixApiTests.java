package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.config.AdminBootstrap;
import com.hiroki.flight_manager.testsupport.MutableClock;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import({TestcontainersConfiguration.class, RoleAndOwnershipMatrixApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class RoleAndOwnershipMatrixApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";
    private static final String ALICE_EMAIL = "alice@matrix.example.com";
    private static final String BOB_EMAIL = "bob@matrix.example.com";
    private static final String EMAIL_SUFFIX = "@matrix.example.com";

    private static final UUID MANILA = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID SINGAPORE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID FLIGHT_800 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID ECONOMY = UUID.fromString("c0000000-0000-0000-0000-000000000001");

    private static final Instant BASE = Instant.parse("2027-01-10T00:00:00Z");
    private static final Instant DEPARTURE = Instant.parse("2027-02-10T01:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @BeforeEach
    void setUp() {
        CLOCK.setInstant(BASE);
        adminBootstrap.run(null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM booking_additional_item");
        jdbc.update("DELETE FROM booking_segment");
        jdbc.update("DELETE FROM booking");
        jdbc.update("DELETE FROM passenger");
        jdbc.update("DELETE FROM crew_assignment");
        jdbc.update("DELETE FROM schedule_cabin_class");
        jdbc.update("DELETE FROM flight_schedule");
        jdbc.update("DELETE FROM crew_member");
        jdbc.update("DELETE FROM app_user WHERE email LIKE ?", "%" + EMAIL_SUFFIX);
    }

    @Test
    void authHealthAndPublicReferenceDataAllowEveryRole() throws Exception {
        String aliceId = register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();
        List<String> tokens = Arrays.asList(null, aliceToken, bobToken, adminToken);

        for (String token : tokens) {
            perform(token, get("/actuator/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"));
            perform(token, get("/api/cities")).andExpect(status().isOk());
            perform(token, get("/api/flights")).andExpect(status().isOk());
            perform(token, get("/api/cabin-classes")).andExpect(status().isOk());
            perform(token, get("/api/additional-items")).andExpect(status().isOk());
            perform(token, get("/api/schedules/search").param("originCityId", MANILA.toString()))
                    .andExpect(status().isOk());
        }

        int index = 0;
        for (String token : tokens) {
            String email = "register-" + index++ + EMAIL_SUFFIX;
            perform(token, post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(credentials(email, PASSWORD)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.role").value("CUSTOMER"));
        }

        for (String token : tokens) {
            perform(token, post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(credentials(ALICE_EMAIL, PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("CUSTOMER"));
        }

        perform(null, get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(aliceToken, get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(aliceId))
                .andExpect(jsonPath("$.email").value(ALICE_EMAIL))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
        perform(bobToken, get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(BOB_EMAIL))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
        perform(adminToken, get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void passengerEndpointsEnforceRoleAndOwnershipMatrix() throws Exception {
        String aliceId = register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();
        String passengerBody = passengerBody("Jane", "Doe");
        String updatedPassengerBody = passengerBody("Alicia", "Smith");

        perform(null, post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passengerBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(adminToken, post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passengerBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));

        String alicePassengerId = JsonPath.read(perform(aliceToken, post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passengerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(aliceId))
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
        String bobPassengerId = JsonPath.read(perform(bobToken, post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passengerBody("Bob", "Jones")))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");

        perform(null, get("/api/passengers"))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/passengers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(alicePassengerId));
        perform(bobToken, get("/api/passengers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bobPassengerId));
        perform(adminToken, get("/api/passengers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id",
                        hasItems(alicePassengerId, bobPassengerId)));

        perform(null, get("/api/passengers/" + alicePassengerId))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/passengers/" + alicePassengerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alicePassengerId));
        perform(bobToken, get("/api/passengers/" + alicePassengerId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        perform(adminToken, get("/api/passengers/" + alicePassengerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alicePassengerId));

        perform(null, put("/api/passengers/" + alicePassengerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPassengerBody))
                .andExpect(status().isUnauthorized());
        perform(bobToken, put("/api/passengers/" + alicePassengerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPassengerBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        perform(adminToken, put("/api/passengers/" + alicePassengerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPassengerBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(aliceToken, put("/api/passengers/" + alicePassengerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPassengerBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Alicia"))
                .andExpect(jsonPath("$.lastName").value("Smith"));

        perform(null, delete("/api/passengers/" + alicePassengerId))
                .andExpect(status().isUnauthorized());
        perform(bobToken, delete("/api/passengers/" + alicePassengerId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        perform(adminToken, delete("/api/passengers/" + alicePassengerId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(aliceToken, delete("/api/passengers/" + alicePassengerId))
                .andExpect(status().isNoContent());
        perform(aliceToken, get("/api/passengers/" + alicePassengerId))
                .andExpect(status().isNotFound());
    }

    @Test
    void bookingEndpointsEnforceRoleAndOwnershipMatrix() throws Exception {
        register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();

        String alicePassengerId = createPassenger(aliceToken, "Alice", "Smith");
        String bobPassengerId = createPassenger(bobToken, "Bob", "Jones");
        String crewId = createCrew(adminToken, "Peter", "Reyes");
        String schedule = createSchedule(adminToken, crewId);
        String fareId = JsonPath.read(schedule, "$.fares[0].id");

        String aliceBookingBody = bookingBody(alicePassengerId, fareId);
        perform(null, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceBookingBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
        perform(adminToken, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceBookingBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceBookingBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        String aliceBooking1 = JsonPath.read(perform(aliceToken, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceBookingBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
        String aliceBooking2 = JsonPath.read(perform(aliceToken, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aliceBookingBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
        String bobBooking = JsonPath.read(perform(bobToken, post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(bobPassengerId, fareId)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");

        perform(null, get("/api/bookings"))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id", hasItems(aliceBooking1, aliceBooking2)));
        perform(bobToken, get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bobBooking));
        perform(adminToken, get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        perform(null, get("/api/bookings/" + aliceBooking1))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/bookings/" + aliceBooking1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(aliceBooking1));
        perform(bobToken, get("/api/bookings/" + aliceBooking1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        perform(adminToken, get("/api/bookings/" + aliceBooking1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(aliceBooking1));

        perform(null, post("/api/bookings/" + aliceBooking1 + "/cancel"))
                .andExpect(status().isUnauthorized());
        perform(bobToken, post("/api/bookings/" + aliceBooking1 + "/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        perform(adminToken, post("/api/bookings/" + aliceBooking1 + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(2088.0));
        perform(aliceToken, post("/api/bookings/" + aliceBooking2 + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(2088.0));
    }

    @Test
    void crewEndpointsEnforceAdminOnlyMatrix() throws Exception {
        register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();
        String crewBody = """
                {"firstName":"Peter","lastName":"Reyes"}
                """;

        perform(null, post("/api/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crewBody))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, post("/api/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crewBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(bobToken, post("/api/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crewBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        String crewId = JsonPath.read(perform(adminToken, post("/api/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crewBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");

        perform(null, get("/api/crew"))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/crew"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, get("/api/crew"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, get("/api/crew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(crewId));

        String updateBody = """
                {"firstName":"Peter","lastName":"Santos"}
                """;
        perform(null, put("/api/crew/" + crewId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, put("/api/crew/" + crewId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, put("/api/crew/" + crewId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, put("/api/crew/" + crewId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Santos"));
    }

    @Test
    void scheduleEndpointsEnforceRoleAndOwnershipMatrix() throws Exception {
        register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();

        String crew1 = createCrew(adminToken, "Peter", "Reyes");
        String crew2 = createCrew(adminToken, "Jose", "Cruz");
        String scheduleBody = scheduleBody(crew1);

        perform(null, post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleBody))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        String scheduleId = JsonPath.read(perform(adminToken, post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");

        String assignmentBody = crewAssignment(crew2, "FLIGHT_ATTENDANT");
        perform(null, post("/api/schedules/" + scheduleId + "/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignmentBody))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, post("/api/schedules/" + scheduleId + "/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignmentBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, post("/api/schedules/" + scheduleId + "/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignmentBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, post("/api/schedules/" + scheduleId + "/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignmentBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.crew", hasSize(2)));

        for (String token : Arrays.asList(null, aliceToken, bobToken, adminToken)) {
            perform(token, get("/api/schedules/search")
                            .param("originCityId", MANILA.toString())
                            .param("destinationCityId", SINGAPORE.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].id").value(scheduleId));
        }

        perform(null, get("/api/schedules"))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/schedules"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, get("/api/schedules"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, get("/api/schedules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(scheduleId));

        perform(null, get("/api/schedules/" + scheduleId))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, get("/api/schedules/" + scheduleId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, get("/api/schedules/" + scheduleId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, get("/api/schedules/" + scheduleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(scheduleId));

        perform(null, delete("/api/schedules/" + scheduleId + "/crew/" + crew2))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, delete("/api/schedules/" + scheduleId + "/crew/" + crew2))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, delete("/api/schedules/" + scheduleId + "/crew/" + crew2))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, delete("/api/schedules/" + scheduleId + "/crew/" + crew2))
                .andExpect(status().isNoContent());
        perform(adminToken, get("/api/schedules/" + scheduleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.crew", hasSize(1)))
                .andExpect(jsonPath("$.crew[0].crewMemberId").value(crew1));

        perform(null, delete("/api/schedules/" + scheduleId))
                .andExpect(status().isUnauthorized());
        perform(aliceToken, delete("/api/schedules/" + scheduleId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(bobToken, delete("/api/schedules/" + scheduleId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, delete("/api/schedules/" + scheduleId))
                .andExpect(status().isNoContent());
        perform(adminToken, get("/api/schedules/" + scheduleId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void reportEndpointsEnforceAdminOnlyMatrix() throws Exception {
        register(ALICE_EMAIL);
        String aliceToken = login(ALICE_EMAIL);
        register(BOB_EMAIL);
        String bobToken = login(BOB_EMAIL);
        String adminToken = loginAdmin();

        perform(null, get("/api/reports/sales")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .param("period", "DAY"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(aliceToken, get("/api/reports/sales")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .param("period", "DAY"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(bobToken, get("/api/reports/sales")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .param("period", "DAY"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, get("/api/reports/sales")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .param("period", "DAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        perform(null, get("/api/reports/crew-assignments")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(aliceToken, get("/api/reports/crew-assignments")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.timestamp").value(BASE.toString()));
        perform(bobToken, get("/api/reports/crew-assignments")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        perform(adminToken, get("/api/reports/crew-assignments")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request)
            throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private String register(String email) throws Exception {
        String body = perform(null, post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String login(String email) throws Exception {
        return login(email, PASSWORD);
    }

    private String login(String email, String password) throws Exception {
        String body = perform(null, post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String loginAdmin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private String credentials(String email, String password) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
    }

    private String passengerBody(String firstName, String lastName) {
        return """
                {"firstName":"%s","lastName":"%s","birthDate":"1990-01-01","gender":"FEMALE"}
                """.formatted(firstName, lastName);
    }

    private String createPassenger(String token, String firstName, String lastName) throws Exception {
        String body = perform(token, post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passengerBody(firstName, lastName)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String createCrew(String token, String firstName, String lastName) throws Exception {
        String body = perform(token, post("/api/crew")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"%s","lastName":"%s"}
                                """.formatted(firstName, lastName)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String createSchedule(String token, String crewId) throws Exception {
        return perform(token, post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleBody(crewId)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String scheduleBody(String crewId) {
        return """
                {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                 "fares":[{"cabinClassId":"%s","farePrice":2088.00,"seatCapacity":10}],
                 "crew":[%s]}
                """.formatted(FLIGHT_800, DEPARTURE, DEPARTURE.plus(Duration.ofHours(3)),
                ECONOMY, crewAssignment(crewId, "PILOT"));
    }

    private String crewAssignment(String crewId, String role) {
        return """
                {"crewMemberId":"%s","role":"%s"}
                """.formatted(crewId, role);
    }

    private String bookingBody(String passengerId, String fareId) {
        return """
                {"passengerId":"%s","legs":["%s"]}
                """.formatted(passengerId, fareId);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
