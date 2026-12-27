package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.config.AdminBootstrap;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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

@Import({TestcontainersConfiguration.class, BookingCancellationApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class BookingCancellationApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";

    private static final UUID FLIGHT_800 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID FLIGHT_801 = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    private static final UUID ECONOMY = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID BUSINESS = UUID.fromString("c0000000-0000-0000-0000-000000000002");
    private static final UUID BAGGAGE = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    private static final UUID TERMINAL_FEES = UUID.fromString("d0000000-0000-0000-0000-000000000002");
    private static final UUID INSURANCE = UUID.fromString("d0000000-0000-0000-0000-000000000003");

    private static final Instant BASE = Instant.parse("2027-01-10T00:00:00Z");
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
        jdbc.update("DELETE FROM app_user WHERE email LIKE '%@test.example.com' AND email <> ?",
                ADMIN_EMAIL);
        jdbc.update("UPDATE additional_item SET unit_price = 237.00, is_active = true WHERE id = ?",
                BAGGAGE);
        jdbc.update("UPDATE additional_item SET unit_price = 273.00, is_active = true WHERE id = ?",
                TERMINAL_FEES);
        jdbc.update("UPDATE additional_item SET unit_price = 208.00, is_active = true WHERE id = ?",
                INSURANCE);
    }

    @Test
    void cancelWithinGracePeriodRefundsFullTotalIncludingAddOnsAndReleasesSeats()
            throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("grace@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        Instant departure = CLOCK.instant().plus(Duration.ofDays(30));
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 1),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule);

        String created = createBooking(customerToken, passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 1) + "]");
        String bookingId = JsonPath.read(created, "$.id");

        Instant cancelAt = CLOCK.instant().plus(Duration.ofHours(24));
        CLOCK.setInstant(cancelAt);

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.legs", hasSize(1)))
                .andExpect(jsonPath("$.addOns", hasSize(1)))
                .andExpect(jsonPath("$.totalCost").value(2296.0))
                .andExpect(jsonPath("$.cancelledAt").value(cancelAt.toString()))
                .andExpect(jsonPath("$.refundAmount").value(2296.0));

        assertEquals("CANCELLED", jdbc.queryForObject(
                "SELECT status FROM booking WHERE id = ?", String.class, UUID.fromString(bookingId)));
        assertEquals(Timestamp.from(cancelAt), jdbc.queryForObject(
                "SELECT cancelled_at FROM booking WHERE id = ?", Timestamp.class,
                UUID.fromString(bookingId)));
        assertEquals(0, new BigDecimal("2296.00").compareTo(jdbc.queryForObject(
                "SELECT refund_amount FROM booking WHERE id = ?", BigDecimal.class,
                UUID.fromString(bookingId))));

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("BOOKING_ALREADY_CANCELLED"));

        createBooking(customerToken, passengerId, List.of(fareId), null);
        assertEquals(2, count("SELECT count(*) FROM booking"));
    }

    @Test
    void gracePeriodAndRoundingBoundaries() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("boundaries@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        // Booked exactly 7 days ahead, cancelled exactly 24h after booking: 100%.
        Instant t0 = CLOCK.instant();
        Instant departureA = t0.plus(Duration.ofDays(7));
        String fareA = fareIdFor(createSchedule(adminToken, FLIGHT_801.toString(), departureA,
                departureA.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "1001.00", 5), crew(crewId, "PILOT")));
        String bookingA = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fareA), null), "$.id");
        CLOCK.setInstant(t0.plus(Duration.ofHours(24)));
        mockMvc.perform(post("/api/bookings/" + bookingA + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(1001.0));

        // Booked 7 days minus 1 second ahead: 50% of PHP 1,001.00 rounds up to 501.00.
        Instant nowB = CLOCK.instant();
        Instant departureB = nowB.plus(Duration.ofDays(7)).minusSeconds(1);
        String fareB = fareIdFor(createSchedule(adminToken, FLIGHT_801.toString(), departureB,
                departureB.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "1001.00", 5), crew(crewId, "PILOT")));
        String bookingB = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fareB), null), "$.id");
        mockMvc.perform(post("/api/bookings/" + bookingB + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(501.0));

        // Booked 30 days ahead, cancelled 24h + 1s after booking: past grace, 50%.
        Instant nowC = CLOCK.instant();
        Instant departureC = nowC.plus(Duration.ofDays(30));
        String fareC = fareIdFor(createSchedule(adminToken, FLIGHT_801.toString(), departureC,
                departureC.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "1001.00", 5), crew(crewId, "PILOT")));
        String bookingC = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fareC), null), "$.id");
        CLOCK.setInstant(nowC.plus(Duration.ofHours(24)).plusSeconds(1));
        mockMvc.perform(post("/api/bookings/" + bookingC + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(501.0));

        // 50% includes add-ons: (1001.00 + 208.00) * 0.5 = 604.50 -> 605.00.
        Instant nowD = CLOCK.instant();
        Instant departureD = nowD.plus(Duration.ofDays(3));
        String fareD = fareIdFor(createSchedule(adminToken, FLIGHT_800.toString(), departureD,
                departureD.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "1001.00", 5), crew(crewId, "PILOT")));
        String bookingD = JsonPath.read(createBooking(customerToken, passengerId, List.of(fareD),
                "[" + addOn(INSURANCE.toString(), 1) + "]"), "$.id");
        mockMvc.perform(post("/api/bookings/" + bookingD + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.totalCost").value(1209.0))
                .andExpect(jsonPath("$.refundAmount").value(605.0));
    }

    @Test
    void cancellationWindowUsesEarliestDepartureAndInclusive24HourBoundary()
            throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("window@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        Instant t0 = CLOCK.instant();
        Instant departure1 = t0.plus(Duration.ofDays(10));
        Instant arrival1 = departure1.plus(Duration.ofHours(3));
        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(), departure1, arrival1,
                fare(ECONOMY.toString(), "1000.00", 1), crew(crewId, "PILOT"));
        String fare1 = fareIdFor(schedule1);
        Instant departure2 = arrival1.plus(Duration.ofHours(2));
        String schedule2 = createSchedule(adminToken, FLIGHT_800.toString(), departure2,
                departure2.plus(Duration.ofHours(3)),
                fare(BUSINESS.toString(), "500.00", 5), crew(crewId, "FIRST_OFFICER"));
        String fare2 = fareIdFor(schedule2);

        String bookingId = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fare1, fare2), null), "$.id");

        CLOCK.setInstant(departure1.minus(Duration.ofHours(24)).plusSeconds(1));
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CANCELLATION_WINDOW_CLOSED"));
        assertEquals("CONFIRMED", jdbc.queryForObject(
                "SELECT status FROM booking WHERE id = ?", String.class, UUID.fromString(bookingId)));
        assertEquals(1, count("SELECT count(*) FROM booking WHERE id = '" + bookingId
                + "' AND cancelled_at IS NULL AND refund_amount = 0.00"));
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fare1), null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_CAPACITY"));

        CLOCK.setInstant(departure1.minus(Duration.ofHours(24)));
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.totalCost").value(1500.0))
                .andExpect(jsonPath("$.refundAmount").value(750.0));
    }

    @Test
    void cancelAccessControlOwnershipAndErrors() throws Exception {
        String adminToken = loginAdmin();
        String aliceToken = loginCustomer("alice@test.example.com");
        String bobToken = loginCustomer("bob@test.example.com");
        String alicePassenger = createPassenger(aliceToken, "Alice", "Smith");
        String bobPassenger = createPassenger(bobToken, "Bob", "Jones");
        Instant departure = CLOCK.instant().plus(Duration.ofDays(30));
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule);

        String aliceBooking1 = JsonPath.read(
                createBooking(aliceToken, alicePassenger, List.of(fareId), null), "$.id");
        String aliceBooking2 = JsonPath.read(
                createBooking(aliceToken, alicePassenger, List.of(fareId), null), "$.id");
        String bobBooking = JsonPath.read(
                createBooking(bobToken, bobPassenger, List.of(fareId), null), "$.id");

        mockMvc.perform(post("/api/bookings/" + aliceBooking1 + "/cancel"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/bookings/" + aliceBooking1 + "/cancel")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        assertEquals("CONFIRMED", jdbc.queryForObject(
                "SELECT status FROM booking WHERE id = ?", String.class,
                UUID.fromString(aliceBooking1)));
        mockMvc.perform(post("/api/bookings/not-a-uuid/cancel")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/bookings/" + UUID.randomUUID() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/bookings/" + aliceBooking1 + "/cancel")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(2088.0));
        mockMvc.perform(post("/api/bookings/" + aliceBooking2 + "/cancel")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refundAmount").value(2088.0));
        mockMvc.perform(post("/api/bookings/" + aliceBooking2 + "/cancel")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("BOOKING_ALREADY_CANCELLED"));
        mockMvc.perform(post("/api/bookings/" + bobBooking + "/cancel")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledAt").value(CLOCK.instant().toString()));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/bookings/" + aliceBooking1)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty())
                .andExpect(jsonPath("$.refundAmount").value(2088.0));
        assertEquals(0, count("SELECT count(*) FROM booking WHERE cancelled_at IS NULL"));
            }

    private String createBooking(
            String token,
            String passengerId,
            List<String> legIds,
            String addOnsJson
    ) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, legIds, addOnsJson)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String bookingBody(String passengerId, List<String> legIds, String addOnsJson) {
        String legs = legIds.stream()
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(","));
        String addOnsPart = addOnsJson == null ? "" : ",\"addOns\":" + addOnsJson;
        return "{\"passengerId\":\"%s\",\"legs\":[%s]%s}"
                .formatted(passengerId, legs, addOnsPart);
    }

    private String addOn(String itemId, int quantity) {
        return "{\"itemId\":\"%s\",\"quantity\":%d}".formatted(itemId, quantity);
    }

    private String createPassenger(String token, String firstName, String lastName)
            throws Exception {
        String body = mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"%s","lastName":"%s",
                                 "birthDate":"1990-01-01","gender":"FEMALE"}
                                """.formatted(firstName, lastName)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String createCrew(String token, String firstName, String lastName) throws Exception {
        String body = mockMvc.perform(post("/api/crew")
                        .header("Authorization", "Bearer " + token)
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

    private String createSchedule(
            String token,
            String flightId,
            Instant departure,
            Instant arrival,
            String faresJson,
            String crewJson
    ) throws Exception {
        String body = """
                {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                 "fares":[%s],"crew":[%s]}
                """.formatted(flightId, departure.toString(), arrival.toString(), faresJson,
                crewJson);
        return mockMvc.perform(post("/api/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String fare(String cabinClassId, String price, long seatCapacity) {
        return """
                {"cabinClassId":"%s","farePrice":%s,"seatCapacity":%d}
                """.formatted(cabinClassId, price, seatCapacity);
    }

    private String crew(String crewMemberId, String role) {
        return """
                {"crewMemberId":"%s","role":"%s"}
                """.formatted(crewMemberId, role);
    }

    private String fareIdFor(String scheduleResponse) {
        List<String> fareIds = JsonPath.read(scheduleResponse, "$.fares[*].id");
        return fareIds.get(0);
    }

    private int count(String sql) {
        Integer result = jdbc.queryForObject(sql, Integer.class);
        return result == null ? 0 : result;
    }

    private String loginAdmin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private String loginCustomer(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        return login(email, PASSWORD);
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

    static final class MutableClock extends Clock {

        private volatile Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
