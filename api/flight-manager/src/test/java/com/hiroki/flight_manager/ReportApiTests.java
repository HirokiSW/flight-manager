package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

@Import({TestcontainersConfiguration.class, ReportApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class ReportApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";

    private static final UUID MANILA = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID SINGAPORE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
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
    void salesReportAggregatesMultiLegBookingsAddOnsRefundsAndFees() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("sales@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        Instant departure1 = Instant.parse("2027-03-20T01:00:00Z");
        Instant arrival1 = departure1.plus(Duration.ofHours(3));
        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(), departure1, arrival1,
                fare(ECONOMY.toString(), "2088.00", 10), crew(crewId, "PILOT"));
        String fare1 = fareIdFor(schedule1, "ECONOMY");

        Instant departure2 = Instant.parse("2027-03-20T05:00:00Z");
        String schedule2 = createSchedule(adminToken, FLIGHT_800.toString(), departure2,
                departure2.plus(Duration.ofHours(3)),
                fare(BUSINESS.toString(), "4276.00", 10), crew(crewId, "FIRST_OFFICER"));
        String fare2 = fareIdFor(schedule2, "BUSINESS");

        String schedule3 = createSchedule(adminToken, FLIGHT_801.toString(),
                Instant.parse("2027-03-21T01:00:00Z"), Instant.parse("2027-03-21T04:00:00Z"),
                fare(ECONOMY.toString(), "2088.00", 20), crew(crewId, "FLIGHT_ATTENDANT"));
        String fare3 = fareIdFor(schedule3, "ECONOMY");

        String schedule4 = createSchedule(adminToken, FLIGHT_800.toString(),
                Instant.parse("2027-03-22T01:00:00Z"), Instant.parse("2027-03-22T04:00:00Z"),
                fare(ECONOMY.toString(), "1000.00", 20), crew(crewId, "PILOT"));
        String fare4 = fareIdFor(schedule4, "ECONOMY");

        // Booking 1: 2 legs + 3 add-ons = 2088 + 4276 + 474 + 273 + 208 = 7319.00
        String booking1 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fare1, fare2), "[" + addOn(BAGGAGE.toString(), 2) + ","
                        + addOn(TERMINAL_FEES.toString(), 1) + ","
                        + addOn(INSURANCE.toString(), 1) + "]"), "$.id");
        // Booking 2: 1 leg, cancelled with 50% refund.
        String booking2 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fare3), null), "$.id");
        // Booking 3: 1 leg, cancelled with 0% refund.
        String booking3 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fare3), null), "$.id");
        // Booking 4: booked before range, cancelled inside range.
        String booking4 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fare4), null), "$.id");

        setBookedAt(booking1, Instant.parse("2027-03-10T02:00:00Z"));
        setBookedAt(booking2, Instant.parse("2027-03-10T03:00:00Z"));
        setBookedAt(booking3, Instant.parse("2027-03-10T04:00:00Z"));
        setBookedAt(booking4, Instant.parse("2027-03-09T15:00:00Z"));
        setCancelled(booking2, Instant.parse("2027-03-12T01:00:00Z"), "1044.00");
        setCancelled(booking3, Instant.parse("2027-03-12T02:00:00Z"), "0.00");
        setCancelled(booking4, Instant.parse("2027-03-11T00:00:00Z"), "500.00");

        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].bucket", contains("2027-03-10", "2027-03-11", "2027-03-12")))
                .andExpect(jsonPath("$[0].gross").value(11495.0))
                .andExpect(jsonPath("$[0].refunds").value(0.0))
                .andExpect(jsonPath("$[0].cancellations").value(0))
                .andExpect(jsonPath("$[0].fees").value(0.0))
                .andExpect(jsonPath("$[0].net").value(11495.0))
                .andExpect(jsonPath("$[1].gross").value(0.0))
                .andExpect(jsonPath("$[1].refunds").value(500.0))
                .andExpect(jsonPath("$[1].cancellations").value(1))
                .andExpect(jsonPath("$[1].fees").value(500.0))
                .andExpect(jsonPath("$[1].net").value(-500.0))
                .andExpect(jsonPath("$[2].gross").value(0.0))
                .andExpect(jsonPath("$[2].refunds").value(1044.0))
                .andExpect(jsonPath("$[2].cancellations").value(2))
                .andExpect(jsonPath("$[2].fees").value(3132.0))
                .andExpect(jsonPath("$[2].net").value(-1044.0));
    }

    @Test
    void salesReportBucketsManilaBoundariesAndPeriods() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("periods@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(),
                Instant.parse("2027-03-20T01:00:00Z"), Instant.parse("2027-03-20T04:00:00Z"),
                fare(ECONOMY.toString(), "1000.00", 10), crew(crewId, "PILOT"));
        String schedule2 = createSchedule(adminToken, FLIGHT_801.toString(),
                Instant.parse("2027-03-21T01:00:00Z"), Instant.parse("2027-03-21T04:00:00Z"),
                fare(ECONOMY.toString(), "2000.00", 10), crew(crewId, "PILOT"));
        String schedule3 = createSchedule(adminToken, FLIGHT_801.toString(),
                Instant.parse("2027-03-22T01:00:00Z"), Instant.parse("2027-03-22T04:00:00Z"),
                fare(ECONOMY.toString(), "3000.00", 10), crew(crewId, "PILOT"));

        String booking1 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fareIdFor(schedule1, "ECONOMY")), null), "$.id");
        String booking2 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fareIdFor(schedule2, "ECONOMY")), null), "$.id");
        String booking3 = JsonPath.read(createBooking(customerToken, passengerId,
                List.of(fareIdFor(schedule3, "ECONOMY")), null), "$.id");

        // 2027-03-10 23:59:59 Manila vs 2027-03-11 00:00:00 Manila.
        setBookedAt(booking1, Instant.parse("2027-03-10T15:59:59Z"));
        setBookedAt(booking2, Instant.parse("2027-03-10T16:00:00Z"));
        setBookedAt(booking3, Instant.parse("2027-03-16T00:00:00Z"));

        // DAY: 23:59 and 00:00 Manila fall on different days.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-11")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].bucket", contains("2027-03-10", "2027-03-11")))
                .andExpect(jsonPath("$[0].gross").value(1000.0))
                .andExpect(jsonPath("$[1].gross").value(2000.0));

        // WEEK: weeks start Monday; partial edge bucket starts 2027-03-08.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-17")
                        .param("period", "WEEK")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].bucket", contains("2027-03-08", "2027-03-15")))
                .andExpect(jsonPath("$[0].gross").value(3000.0))
                .andExpect(jsonPath("$[1].gross").value(3000.0));

        // MONTH: partial edge buckets, empty middle month has zeros.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-02-15")
                        .param("to", "2027-03-16")
                        .param("period", "MONTH")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].bucket", contains("2027-02-01", "2027-03-01")))
                .andExpect(jsonPath("$[0].gross").value(0.0))
                .andExpect(jsonPath("$[0].refunds").value(0.0))
                .andExpect(jsonPath("$[0].cancellations").value(0))
                .andExpect(jsonPath("$[0].fees").value(0.0))
                .andExpect(jsonPath("$[0].net").value(0.0))
                .andExpect(jsonPath("$[1].gross").value(6000.0));

        // YEAR.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2026-06-01")
                        .param("to", "2027-06-01")
                        .param("period", "YEAR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].bucket", contains("2026-01-01", "2027-01-01")))
                .andExpect(jsonPath("$[0].gross").value(0.0))
                .andExpect(jsonPath("$[1].gross").value(6000.0));
    }

    @Test
    void reportsRequireAdminAndValidateParameters() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("access@test.example.com");

        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .param("period", "DAY"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));

        // Empty periods: sales returns zero rows per bucket; crew returns empty list.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].bucket", contains("2027-04-01", "2027-04-02")))
                .andExpect(jsonPath("$[0].gross").value(0.0))
                .andExpect(jsonPath("$[1].gross").value(0.0));
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-04-01")
                        .param("to", "2027-04-02")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Validation: from after to, span over 5 years, missing/invalid params.
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-12")
                        .param("to", "2027-03-10")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-03-12")
                        .param("to", "2027-03-10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-01-01")
                        .param("to", "2032-01-02")
                        .param("period", "YEAR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-01-01")
                        .param("to", "2032-01-02")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-01-01")
                        .param("to", "2032-01-01")
                        .param("period", "YEAR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));
        mockMvc.perform(get("/api/reports/sales")
                        .param("to", "2027-03-10")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-12")
                        .param("period", "HOUR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reports/sales")
                        .param("from", "not-a-date")
                        .param("to", "2027-03-12")
                        .param("period", "DAY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crewAssignmentsReportFiltersByManilaDepartureAndSorts() throws Exception {
        String adminToken = loginAdmin();
        String crewA = createCrew(adminToken, "Peter", "Reyes");
        String crewB = createCrew(adminToken, "Maria", "Ramos");

        Instant departure1 = Instant.parse("2027-03-10T15:59:59Z");
        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(), departure1,
                departure1.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10), crew(crewA, "PILOT"));
        String schedule1Id = JsonPath.read(schedule1, "$.id");

        Instant departure2 = Instant.parse("2027-03-10T16:00:00Z");
        String schedule2 = createSchedule(adminToken, FLIGHT_800.toString(), departure2,
                departure2.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10), crew(crewB, "FIRST_OFFICER"));
        String schedule2Id = JsonPath.read(schedule2, "$.id");

        Instant departure3 = Instant.parse("2027-03-12T02:00:00Z");
        String schedule3 = createSchedule(adminToken, FLIGHT_801.toString(), departure3,
                departure3.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(crewA, "FLIGHT_ATTENDANT") + "," + crew(crewB, "PILOT"));
        String schedule3Id = JsonPath.read(schedule3, "$.id");

        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-03-11")
                        .param("to", "2027-03-12")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].scheduleId").value(schedule2Id))
                .andExpect(jsonPath("$[0].flightId").value(FLIGHT_800.toString()))
                .andExpect(jsonPath("$[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$[0].originCityId").value(MANILA.toString()))
                .andExpect(jsonPath("$[0].destinationCityId").value(SINGAPORE.toString()))
                .andExpect(jsonPath("$[0].departureAt").value(departure2.toString()))
                .andExpect(jsonPath("$[0].arrivalAt")
                        .value(departure2.plus(Duration.ofHours(3)).toString()))
                .andExpect(jsonPath("$[0].crewMemberId").value(crewB))
                .andExpect(jsonPath("$[0].firstName").value("Maria"))
                .andExpect(jsonPath("$[0].lastName").value("Ramos"))
                .andExpect(jsonPath("$[0].role").value("FIRST_OFFICER"))
                .andExpect(jsonPath("$[1].scheduleId").value(schedule3Id))
                .andExpect(jsonPath("$[2].scheduleId").value(schedule3Id));

        mockMvc.perform(get("/api/reports/crew-assignments")
                        .param("from", "2027-03-10")
                        .param("to", "2027-03-10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].scheduleId").value(schedule1Id))
                .andExpect(jsonPath("$[0].crewMemberId").value(crewA))
                .andExpect(jsonPath("$[0].role").value("PILOT"));
    }

    private void setBookedAt(String bookingId, Instant bookedAt) {
        jdbc.update("UPDATE booking SET booked_at = ? WHERE id = ?",
                Timestamp.from(bookedAt), UUID.fromString(bookingId));
    }

    private void setCancelled(String bookingId, Instant cancelledAt, String refundAmount) {
        jdbc.update("""
                UPDATE booking
                SET status = 'CANCELLED', cancelled_at = ?, refund_amount = ?
                WHERE id = ?
                """, Timestamp.from(cancelledAt), new BigDecimal(refundAmount),
                UUID.fromString(bookingId));
    }

    private String createBooking(
            String token,
            String passengerId,
            List<String> legIds,
            String addOnsJson
    ) throws Exception {
        String legs = legIds.stream()
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(","));
        String addOnsPart = addOnsJson == null ? "" : ",\"addOns\":" + addOnsJson;
        String body = "{\"passengerId\":\"%s\",\"legs\":[%s]%s}"
                .formatted(passengerId, legs, addOnsPart);
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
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

    private String fareIdFor(String scheduleResponse, String cabinClassName) {
        List<String> fareIds = JsonPath.read(scheduleResponse, "$.fares[*].id");
        List<String> names = JsonPath.read(scheduleResponse, "$.fares[*].cabinClassName");
        int index = names.indexOf(cabinClassName);
        if (index < 0) {
            throw new IllegalArgumentException("No fare for " + cabinClassName);
        }
        return fareIds.get(index);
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
