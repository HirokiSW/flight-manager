package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.config.AdminBootstrap;
import com.hiroki.flight_manager.testsupport.MutableClock;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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

@Import({TestcontainersConfiguration.class, FullFlowApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class FullFlowApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";
    private static final String CUSTOMER_EMAIL = "flow@flow.example.com";

    private static final UUID MANILA = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID SINGAPORE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID FLIGHT_800 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID ECONOMY = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID INSURANCE = UUID.fromString("d0000000-0000-0000-0000-000000000003");

    private static final Instant BASE = Instant.parse("2027-01-10T00:00:00Z");
    private static final Instant DEPARTURE = Instant.parse("2027-02-10T01:00:00Z");
    private static final Instant ARRIVAL = DEPARTURE.plus(Duration.ofHours(3));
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
        jdbc.update("DELETE FROM app_user WHERE email = ?", CUSTOMER_EMAIL);
    }

    @Test
    void fullHttpFlowFromRegisterThroughBookingAndCancellation() throws Exception {
        // Register, login, and read the current user.
        String registerBody = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(CUSTOMER_EMAIL, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(CUSTOMER_EMAIL))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String userId = JsonPath.read(registerBody, "$.id");
        assertEquals(Timestamp.from(BASE), jdbc.queryForObject(
                "SELECT created_at FROM app_user WHERE id = ?",
                Timestamp.class, UUID.fromString(userId)));

        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(CUSTOMER_EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.expiresAt")
                        .value(BASE.plusSeconds(120 * 60).toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String customerToken = JsonPath.read(loginBody, "$.token");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value(CUSTOMER_EMAIL))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        // Admin creates a crew member and a schedule with one seat.
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String crewBody = mockMvc.perform(post("/api/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Peter","lastName":"Reyes"}
                                """))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String crewId = JsonPath.read(crewBody, "$.id");

        String scheduleBody = mockMvc.perform(post("/api/schedules")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                                 "fares":[{"cabinClassId":"%s","farePrice":2088.00,"seatCapacity":1}],
                                 "crew":[{"crewMemberId":"%s","role":"PILOT"}]}
                                """.formatted(FLIGHT_800, DEPARTURE, ARRIVAL, ECONOMY, crewId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.fares", hasSize(1)))
                .andExpect(jsonPath("$.crew", hasSize(1)))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String scheduleId = JsonPath.read(scheduleBody, "$.id");
        String fareId = JsonPath.read(scheduleBody, "$.fares[0].id");

        // Customer creates a passenger.
        String passengerBody = mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"1990-01-01","gender":"FEMALE"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(userId))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String passengerId = JsonPath.read(passengerBody, "$.id");

        // Public catalog and schedule search show one seat available.
        mockMvc.perform(get("/api/cities")).andExpect(status().isOk());
        mockMvc.perform(get("/api/flights")).andExpect(status().isOk());
        mockMvc.perform(get("/api/cabin-classes")).andExpect(status().isOk());
        mockMvc.perform(get("/api/additional-items")).andExpect(status().isOk());
        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", SINGAPORE.toString())
                        .param("date", "2027-02-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(scheduleId))
                .andExpect(jsonPath("$.content[0].fares[0].seatsLeft").value(1));

        // Customer books the only seat with an add-on.
        String bookingRequestBody = """
                {"passengerId":"%s","legs":["%s"],
                 "addOns":[{"itemId":"%s","quantity":1}]}
                """.formatted(passengerId, fareId, INSURANCE);
        String bookingBody = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingRequestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.reference",
                        matchesPattern("FM-2027-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{5}")))
                .andExpect(jsonPath("$.passenger.id").value(passengerId))
                .andExpect(jsonPath("$.legs", hasSize(1)))
                .andExpect(jsonPath("$.legs[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.addOns", hasSize(1)))
                .andExpect(jsonPath("$.totalCost").value(2296.0))
                .andExpect(jsonPath("$.bookedAt").value(BASE.toString()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.refundAmount").value(0.0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String bookingId = JsonPath.read(bookingBody, "$.id");
        String reference = JsonPath.read(bookingBody, "$.reference");

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", SINGAPORE.toString())
                        .param("date", "2027-02-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fares[0].seatsLeft").value(0));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingRequestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_CAPACITY"));

        // Both customer and admin can read the booking; customer list shows it.
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.reference").value(reference))
                .andExpect(jsonPath("$.totalCost").value(2296.0));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bookingId));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bookingId));

        // Cancel within the grace window: full refund and seat released.
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value(BASE.toString()))
                .andExpect(jsonPath("$.totalCost").value(2296.0))
                .andExpect(jsonPath("$.refundAmount").value(2296.0));

        assertEquals("CANCELLED", jdbc.queryForObject(
                "SELECT status FROM booking WHERE id = ?", String.class, UUID.fromString(bookingId)));
        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", SINGAPORE.toString())
                        .param("date", "2027-02-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fares[0].seatsLeft").value(1));

        // Admin reports reflect the booking/cancellation and the crew assignment.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-01-10")
                        .param("to", "2027-01-10")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bucket").value("2027-01-10"))
                .andExpect(jsonPath("$[0].gross").value(2296.0))
                .andExpect(jsonPath("$[0].refunds").value(2296.0))
                .andExpect(jsonPath("$[0].cancellations").value(1))
                .andExpect(jsonPath("$[0].fees").value(0.0))
                .andExpect(jsonPath("$[0].net").value(0.0));
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-02-10")
                        .param("to", "2027-02-10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].scheduleId").value(scheduleId))
                .andExpect(jsonPath("$[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$[0].crewMemberId").value(crewId))
                .andExpect(jsonPath("$[0].role").value("PILOT"));
    }

    private String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.token");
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
