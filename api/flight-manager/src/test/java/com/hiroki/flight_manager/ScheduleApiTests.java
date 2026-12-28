package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.config.AdminBootstrap;
import com.hiroki.flight_manager.testsupport.MutableClock;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@Import({TestcontainersConfiguration.class, ScheduleApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class ScheduleApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";

    private static final UUID MANILA = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID SINGAPORE = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID FLIGHT_800 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID FLIGHT_801 = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    private static final UUID ECONOMY = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID BUSINESS = UUID.fromString("c0000000-0000-0000-0000-000000000002");

    private static final Instant NOW = Instant.parse("2027-02-10T00:00:00Z");
    private static final Instant BASE = NOW.plus(Duration.ofDays(30));
    private static final MutableClock CLOCK = new MutableClock(NOW);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @BeforeEach
    void ensureAdmin() {
        CLOCK.setInstant(NOW);
        adminBootstrap.run(null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM booking_segment");
        jdbc.update("DELETE FROM booking_additional_item");
        jdbc.update("DELETE FROM booking");
        jdbc.update("DELETE FROM passenger");
        jdbc.update("DELETE FROM crew_assignment");
        jdbc.update("DELETE FROM schedule_cabin_class");
        jdbc.update("DELETE FROM flight_schedule");
        jdbc.update("DELETE FROM crew_member");
        jdbc.update("DELETE FROM app_user WHERE email LIKE '%@test.example.com' AND email <> ?", ADMIN_EMAIL);
    }

    @Test
    void adminCanCreateReadListAndDeleteSchedule() throws Exception {
        String adminToken = loginAdmin();
        String peterId = createCrew(adminToken, "Peter", "Reyes");
        String joseId = createCrew(adminToken, "Jose", "Cruz");

        Instant departure = BASE;
        Instant arrival = BASE.plus(Duration.ofHours(3).plusMinutes(30));
        String body = createSchedule(
                adminToken,
                FLIGHT_800.toString(),
                departure,
                arrival,
                fare(ECONOMY.toString(), "2088.00", 180) + "," + fare(BUSINESS.toString(), "4276.00", 20),
                crew(peterId, "PILOT") + "," + crew(joseId, "FLIGHT_ATTENDANT"));

        String id = JsonPath.read(body, "$.id");
        String businessFareId = JsonPath.read(body, "$.fares[0].id");
        String economyFareId = JsonPath.read(body, "$.fares[1].id");

        mockMvc.perform(get("/api/schedules/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.flightId").value(FLIGHT_800.toString()))
                .andExpect(jsonPath("$.flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.originCityId").value(MANILA.toString()))
                .andExpect(jsonPath("$.destinationCityId").value(SINGAPORE.toString()))
                .andExpect(jsonPath("$.departureAt").value(departure.toString()))
                .andExpect(jsonPath("$.arrivalAt").value(arrival.toString()))
                .andExpect(jsonPath("$.fares", hasSize(2)))
                .andExpect(jsonPath("$.fares[0].id").value(businessFareId))
                .andExpect(jsonPath("$.fares[0].cabinClassId").value(BUSINESS.toString()))
                .andExpect(jsonPath("$.fares[0].cabinClassName").value("BUSINESS"))
                .andExpect(jsonPath("$.fares[0].farePrice").value(4276.0))
                .andExpect(jsonPath("$.fares[0].seatCapacity").value(20))
                .andExpect(jsonPath("$.fares[1].id").value(economyFareId))
                .andExpect(jsonPath("$.fares[1].cabinClassId").value(ECONOMY.toString()))
                .andExpect(jsonPath("$.fares[1].cabinClassName").value("ECONOMY"))
                .andExpect(jsonPath("$.fares[1].farePrice").value(2088.0))
                .andExpect(jsonPath("$.fares[1].seatCapacity").value(180))
                .andExpect(jsonPath("$.crew", hasSize(2)))
                .andExpect(jsonPath("$.crew[0].id").isNotEmpty())
                .andExpect(jsonPath("$.crew[0].crewMemberId").value(peterId))
                .andExpect(jsonPath("$.crew[0].firstName").value("Peter"))
                .andExpect(jsonPath("$.crew[0].lastName").value("Reyes"))
                .andExpect(jsonPath("$.crew[0].role").value("PILOT"))
                .andExpect(jsonPath("$.crew[1].crewMemberId").value(joseId))
                .andExpect(jsonPath("$.crew[1].firstName").value("Jose"))
                .andExpect(jsonPath("$.crew[1].lastName").value("Cruz"))
                .andExpect(jsonPath("$.crew[1].role").value("FLIGHT_ATTENDANT"));

        mockMvc.perform(get("/api/schedules").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(delete("/api/schedules/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/schedules/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        assertEquals(0, count("SELECT count(*) FROM flight_schedule"));
        assertEquals(0, count("SELECT count(*) FROM schedule_cabin_class"));
        assertEquals(0, count("SELECT count(*) FROM crew_assignment"));
    }

    @Test
    void createValidatesInputAndSavesNothingOnFailure() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        String validFares = fare(ECONOMY.toString(), "2088.00", 180);
        String validCrew = crew(crewId, "PILOT");

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), NOW.minusSeconds(60),
                        NOW.plusSeconds(3600), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), NOW,
                        BASE.plusSeconds(3600), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE, validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.minusSeconds(1), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        UUID.randomUUID().toString(), BASE, BASE.plusSeconds(3600), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        fare(UUID.randomUUID().toString(), "2088.00", 180), validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        validFares, crew(UUID.randomUUID().toString(), "PILOT"))))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        validFares + "," + fare(ECONOMY.toString(), "100.00", 10), validCrew)))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        validFares, validCrew + "," + crew(crewId, "PILOT"))))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "-1.00", 180), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "100.123", 180), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "2088.00", 0), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600), "", validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3600), validFares, "")))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, """
                        {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                         "fares":[null],"crew":[%s]}
                        """.formatted(FLIGHT_800, iso(BASE), iso(BASE.plusSeconds(3600)), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, """
                        {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                         "fares":[%s],"crew":[null]}
                        """.formatted(FLIGHT_800, iso(BASE), iso(BASE.plusSeconds(3600)), validFares)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, """
                        {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                         "fares":[%s],"crew":[%s]}
                        """.formatted(FLIGHT_800, iso(BASE), iso(BASE.plusSeconds(3600)),
                        validFares, crew(crewId, "CAPTAIN"))))
                .andExpect(status().isBadRequest());

        expectBadRequest(postSchedule(adminToken, "{not valid json"))
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));

        expectBadRequest(postSchedule(adminToken, """
                        {"flightId":"%s","departureAt":"2027-01-25T20:00:00","arrivalAt":"%s",
                         "fares":[%s],"crew":[%s]}
                        """.formatted(FLIGHT_800, iso(BASE.plusSeconds(3600)), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));

        expectBadRequest(postSchedule(adminToken, """
                        {"flightId":"not-a-uuid","departureAt":"%s","arrivalAt":"%s",
                         "fares":[%s],"crew":[%s]}
                        """.formatted(iso(BASE), iso(BASE.plusSeconds(3600)), validFares, validCrew)))
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));

        assertEquals(0, count("SELECT count(*) FROM flight_schedule"));
        assertEquals(0, count("SELECT count(*) FROM schedule_cabin_class"));
        assertEquals(0, count("SELECT count(*) FROM crew_assignment"));
    }

    @Test
    void upperBoundaryValuesAreAcceptedAndOverMaxRejected() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");
        String validCrew = crew(crewId, "PILOT");

        String created = createSchedule(adminToken, FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(4)),
                fare(ECONOMY.toString(), "99999999.99", 2147483647), validCrew);
        Object farePrice = JsonPath.read(created, "$.fares[0].farePrice");
        assertEquals(0, new BigDecimal(farePrice.toString())
                .compareTo(new BigDecimal("99999999.99")));
        mockMvc.perform(get("/api/schedules/" + JsonPath.read(created, "$.id"))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fares[0].farePrice").value(99999999.99))
                .andExpect(jsonPath("$.fares[0].seatCapacity").value(2147483647));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_801.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "100000000.00", 180), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_801.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "2088.00", -1), validCrew)))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        expectBadRequest(postSchedule(adminToken, scheduleBody(
                        FLIGHT_801.toString(), BASE, BASE.plusSeconds(3600),
                        fare(ECONOMY.toString(), "2088.00", 2147483648L), validCrew)))
                .andExpect(status().isBadRequest());

        assertEquals(1, count("SELECT count(*) FROM flight_schedule"));
    }

    @Test
    void duplicateFlightAndDepartureReturns409() throws Exception {
        String adminToken = loginAdmin();
        String crew1 = createCrew(adminToken, "Peter", "Reyes");
        String crew2 = createCrew(adminToken, "Jose", "Cruz");
        String crew3 = createCrew(adminToken, "Maria", "Ramos");

        createSchedule(adminToken, FLIGHT_800.toString(), BASE, BASE.plusSeconds(4 * 3600),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew1, "PILOT"));

        expectConflict(postSchedule(adminToken, scheduleBody(
                        FLIGHT_800.toString(), BASE, BASE.plusSeconds(3 * 3600),
                        fare(ECONOMY.toString(), "2088.00", 180), crew(crew2, "PILOT"))))
                .andExpect(jsonPath("$.error").value("SCHEDULE_CONFLICT"));

        assertEquals(1, count("SELECT count(*) FROM flight_schedule"));
        assertEquals(1, count("SELECT count(*) FROM schedule_cabin_class"));

        createSchedule(adminToken, FLIGHT_801.toString(), BASE, BASE.plusSeconds(4 * 3600),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew3, "PILOT"));
        assertEquals(2, count("SELECT count(*) FROM flight_schedule"));
    }

    @Test
    void overlappingCrewRollsBackAndBackToBackFlightsAreAllowed() throws Exception {
        String adminToken = loginAdmin();
        String crewA = createCrew(adminToken, "Peter", "Reyes");
        String crewB = createCrew(adminToken, "Jose", "Cruz");

        Instant dep1 = BASE;
        Instant arr1 = BASE.plus(Duration.ofHours(3).plusMinutes(30));
        createSchedule(adminToken, FLIGHT_800.toString(), dep1, arr1,
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewA, "PILOT"));

        expectConflict(postSchedule(adminToken, scheduleBody(
                        FLIGHT_801.toString(), BASE.plus(Duration.ofHours(1)), BASE.plus(Duration.ofHours(5)),
                        fare(ECONOMY.toString(), "2088.00", 180) + ","
                                + fare(BUSINESS.toString(), "4276.00", 20),
                        crew(crewA, "PILOT") + "," + crew(crewB, "FLIGHT_ATTENDANT"))))
                .andExpect(jsonPath("$.error").value("CREW_SCHEDULE_OVERLAP"));

        assertEquals(1, count("SELECT count(*) FROM flight_schedule"));
        assertEquals(1, count("SELECT count(*) FROM schedule_cabin_class"));
        assertEquals(1, count("SELECT count(*) FROM crew_assignment"));

        expectConflict(postSchedule(adminToken, scheduleBody(
                        FLIGHT_801.toString(), arr1.minusSeconds(1), arr1.plus(Duration.ofHours(3)),
                        fare(ECONOMY.toString(), "2088.00", 180), crew(crewA, "PILOT"))))
                .andExpect(jsonPath("$.error").value("CREW_SCHEDULE_OVERLAP"));

        String backToBack = createSchedule(adminToken, FLIGHT_801.toString(), arr1,
                arr1.plus(Duration.ofHours(3)), fare(ECONOMY.toString(), "2088.00", 180),
                crew(crewA, "FLIGHT_ATTENDANT"));
        String backToBackId = JsonPath.read(backToBack, "$.id");
        mockMvc.perform(get("/api/schedules/" + backToBackId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(backToBackId))
                .andExpect(jsonPath("$.crew[0].crewMemberId").value(crewA));
    }

    @Test
    void assignmentAddRemoveAndLastCrewIsBlocked() throws Exception {
        String adminToken = loginAdmin();
        String crewA = createCrew(adminToken, "Peter", "Reyes");
        String crewB = createCrew(adminToken, "Jose", "Cruz");
        String crewC = createCrew(adminToken, "Maria", "Ramos");

        Instant dep = BASE;
        Instant arr = BASE.plus(Duration.ofHours(4));
        String schedule = createSchedule(adminToken, FLIGHT_800.toString(), dep, arr,
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewA, "PILOT"));
        String scheduleId = JsonPath.read(schedule, "$.id");

        String added = mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(crewB, "FLIGHT_ATTENDANT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(scheduleId))
                .andExpect(jsonPath("$.fares", hasSize(1)))
                .andExpect(jsonPath("$.crew", hasSize(2)))
                .andExpect(jsonPath("$.crew[0].crewMemberId").value(crewA))
                .andExpect(jsonPath("$.crew[0].role").value("PILOT"))
                .andExpect(jsonPath("$.crew[1].crewMemberId").value(crewB))
                .andExpect(jsonPath("$.crew[1].role").value("FLIGHT_ATTENDANT"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertEquals(2, JsonPath.<List<String>>read(added, "$.crew[*].crewMemberId").size());

        expectConflict(mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(crewB, "PILOT"))))
                .andExpect(jsonPath("$.error").value("CREW_ALREADY_ASSIGNED"));

        expectBadRequest(mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(UUID.randomUUID().toString(), "PILOT"))))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        expectBadRequest(mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"crewMemberId":"%s","role":"CAPTAIN"}
                                """.formatted(crewA))))
                .andExpect(status().isBadRequest());

        expectNotFound(mockMvc.perform(post("/api/schedules/" + UUID.randomUUID() + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(crewB, "PILOT"))))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(delete("/api/schedules/" + scheduleId + "/crew/" + crewB)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertEquals(1, count("SELECT count(*) FROM crew_assignment"));

        mockMvc.perform(get("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.crew", hasSize(1)))
                .andExpect(jsonPath("$.crew[0].crewMemberId").value(crewA));

        expectNotFound(mockMvc.perform(delete("/api/schedules/" + scheduleId + "/crew/" + crewB)
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        expectConflict(mockMvc.perform(delete("/api/schedules/" + scheduleId + "/crew/" + crewA)
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("LAST_CREW_MEMBER"));
        assertEquals(1, count("SELECT count(*) FROM crew_assignment"));

        expectNotFound(mockMvc.perform(delete("/api/schedules/" + UUID.randomUUID()
                        + "/crew/" + crewA)
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        expectNotFound(mockMvc.perform(delete("/api/schedules/" + scheduleId
                        + "/crew/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        String overlapping = createSchedule(adminToken, FLIGHT_801.toString(),
                BASE.plus(Duration.ofHours(2)), BASE.plus(Duration.ofHours(6)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewB, "FLIGHT_ATTENDANT"));
        expectConflict(mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(crewB, "PILOT"))))
                .andExpect(jsonPath("$.error").value("CREW_SCHEDULE_OVERLAP"));
        assertEquals(1, count("SELECT count(*) FROM crew_assignment WHERE flight_schedule_id = '"
                + JsonPath.read(overlapping, "$.id") + "'"));

        String backToBack = createSchedule(adminToken, FLIGHT_800.toString(), arr,
                arr.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewC, "PILOT"));
        mockMvc.perform(post("/api/schedules/" + JsonPath.read(backToBack, "$.id") + "/crew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crew(crewA, "FLIGHT_ATTENDANT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.crew", hasSize(2)));
    }

    @Test
    void deleteScheduleWithBookingsReturns409IncludingCancelled() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");
        String schedule = createSchedule(adminToken, FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(4)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewId, "PILOT"));
        String scheduleId = JsonPath.read(schedule, "$.id");
        String fareId = JsonPath.read(schedule, "$.fares[0].id");

        UUID userId = UUID.randomUUID();
        UUID passengerId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app_user (id, email, password_hash, account_role, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, userId, "fixture@test.example.com", "hash", "CUSTOMER", Timestamp.from(NOW));
        jdbc.update("""
                INSERT INTO passenger (id, user_id, first_name, last_name, birth_date, gender)
                VALUES (?, ?, ?, ?, ?, ?)
                """, passengerId, userId, "Carlito", "Francisco", LocalDate.of(1960, 1, 1), "MALE");
        jdbc.update("""
                INSERT INTO booking
                    (id, passenger_id, booking_reference, booked_at, status, refund_amount)
                VALUES (?, ?, ?, ?, ?, ?)
                """, bookingId, passengerId, "FM-2026-FIXT1", Timestamp.from(NOW),
                "CONFIRMED", BigDecimal.ZERO);
        jdbc.update("""
                INSERT INTO booking_segment
                    (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), bookingId, UUID.fromString(fareId), 1, new BigDecimal("2088.00"));

        expectConflict(mockMvc.perform(delete("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("SCHEDULE_IN_USE"));
        assertEquals(1, count("SELECT count(*) FROM flight_schedule WHERE id = '" + scheduleId + "'"));

        jdbc.update("""
                UPDATE booking
                SET status = 'CANCELLED', cancelled_at = ?, refund_amount = 1044.00
                WHERE id = ?
                """, Timestamp.from(NOW), bookingId);

        expectConflict(mockMvc.perform(delete("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + adminToken)))
                .andExpect(jsonPath("$.error").value("SCHEDULE_IN_USE"));
        mockMvc.perform(get("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void listIsPagedAndSortedByDepartureAt() throws Exception {
        String adminToken = loginAdmin();
        String crew1 = createCrew(adminToken, "Peter", "Reyes");
        String crew2 = createCrew(adminToken, "Jose", "Cruz");
        String crew3 = createCrew(adminToken, "Maria", "Ramos");

        createSchedule(adminToken, FLIGHT_800.toString(), BASE.plus(Duration.ofHours(3)),
                BASE.plus(Duration.ofHours(6)), fare(ECONOMY.toString(), "2088.00", 180),
                crew(crew1, "PILOT"));
        createSchedule(adminToken, FLIGHT_800.toString(), BASE.plus(Duration.ofHours(1)),
                BASE.plus(Duration.ofHours(4)), fare(ECONOMY.toString(), "2088.00", 180),
                crew(crew2, "PILOT"));
        createSchedule(adminToken, FLIGHT_801.toString(), BASE.plus(Duration.ofHours(2)),
                BASE.plus(Duration.ofHours(5)), fare(ECONOMY.toString(), "2088.00", 180),
                crew(crew3, "PILOT"));

        mockMvc.perform(get("/api/schedules").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[*].departureAt", contains(
                        BASE.plus(Duration.ofHours(1)).toString(),
                        BASE.plus(Duration.ofHours(2)).toString(),
                        BASE.plus(Duration.ofHours(3)).toString())))
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/schedules")
                        .param("page", "1")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].departureAt")
                        .value(BASE.plus(Duration.ofHours(3)).toString()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/schedules")
                        .param("size", "1000")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void customerGets403AndAnonymousGets401OnEveryScheduleEndpoint() throws Exception {
        String adminToken = loginAdmin();
        String crewA = createCrew(adminToken, "Peter", "Reyes");
        String schedule = createSchedule(adminToken, FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(4)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewA, "PILOT"));
        String scheduleId = JsonPath.read(schedule, "$.id");
        String customerToken = loginCustomer("customer@test.example.com");
        String newBody = scheduleBody(FLIGHT_800.toString(), BASE.plus(Duration.ofDays(1)),
                BASE.plus(Duration.ofDays(1)).plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewA, "PILOT"));
        String assignBody = crew(crewA, "FLIGHT_ATTENDANT");

        mockMvc.perform(post("/api/schedules")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(newBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(get("/api/schedules").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(get("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(delete("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(delete("/api/schedules/" + scheduleId + "/crew/" + crewA)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/schedules")
                        .contentType(MediaType.APPLICATION_JSON).content(newBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/schedules"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/schedules/" + scheduleId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/schedules/" + scheduleId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/schedules/" + scheduleId + "/crew")
                        .contentType(MediaType.APPLICATION_JSON).content(assignBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/schedules/" + scheduleId + "/crew/" + crewA))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void twoConcurrentOverlappingAssignmentsOnlyOneSucceeds() throws Exception {
        String adminToken = loginAdmin();
        String crewA = createCrew(adminToken, "Peter", "Reyes");
        String crewB = createCrew(adminToken, "Jose", "Cruz");
        String crewC = createCrew(adminToken, "Maria", "Ramos");

        String schedule2 = JsonPath.read(createSchedule(adminToken, FLIGHT_800.toString(),
                BASE, BASE.plus(Duration.ofHours(4)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewB, "PILOT")), "$.id");
        String schedule3 = JsonPath.read(createSchedule(adminToken, FLIGHT_801.toString(),
                BASE.plus(Duration.ofHours(2)), BASE.plus(Duration.ofHours(6)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewC, "PILOT")), "$.id");

        CyclicBarrier barrier = new CyclicBarrier(2);
        String body = crew(crewA, "FLIGHT_ATTENDANT");
        Callable<Integer> addToSchedule2 = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/schedules/" + schedule2 + "/crew")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };
        Callable<Integer> addToSchedule3 = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/schedules/" + schedule3 + "/crew")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> futures = executor.invokeAll(List.of(addToSchedule2, addToSchedule3));
            List<Integer> statuses = futures.stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();

            assertEquals(1, statuses.stream().filter(status -> status == 201).count());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count());
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, count("SELECT count(*) FROM crew_assignment WHERE crew_member_id = '"
                + crewA + "'"));
    }

    @Test
    void twoConcurrentOverlappingScheduleCreatesWithSameCrewOnlyOneSucceeds() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");
        String firstBody = scheduleBody(FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewId, "PILOT"));
        String secondBody = scheduleBody(FLIGHT_801.toString(), BASE.plus(Duration.ofHours(1)),
                BASE.plus(Duration.ofHours(4)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewId, "PILOT"));

        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<MvcResult> createFirst = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/schedules")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(firstBody))
                    .andReturn();
        };
        Callable<MvcResult> createSecond = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/schedules")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(secondBody))
                    .andReturn();
        };

        List<MvcResult> results;
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> futures = executor.invokeAll(List.of(createFirst, createSecond));
            results = futures.stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        } finally {
            executor.shutdownNow();
        }

        List<Integer> statuses = results.stream()
                .map(result -> result.getResponse().getStatus())
                .toList();
        assertEquals(1, statuses.stream().filter(status -> status == 201).count());
        assertEquals(1, statuses.stream().filter(status -> status == 409).count());
        MvcResult rejected = results.stream()
                .filter(result -> result.getResponse().getStatus() == 409)
                .findFirst()
                .orElseThrow();
        assertEquals("CREW_SCHEDULE_OVERLAP",
                JsonPath.read(rejected.getResponse().getContentAsString(), "$.error"));
        assertEquals(1, count("SELECT count(*) FROM flight_schedule"));
        assertEquals(1, count("SELECT count(*) FROM schedule_cabin_class"));
        assertEquals(1, count("SELECT count(*) FROM crew_assignment"));
    }

    private ResultActions postSchedule(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/schedules")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String createSchedule(
            String token,
            String flightId,
            Instant departure,
            Instant arrival,
            String faresJson,
            String crewJson
    ) throws Exception {
        return postSchedule(token, scheduleBody(flightId, departure, arrival, faresJson, crewJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String scheduleBody(
            String flightId,
            Instant departure,
            Instant arrival,
            String faresJson,
            String crewJson
    ) {
        String departureText = OffsetDateTime.ofInstant(departure, ZoneOffset.ofHours(8))
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        String arrivalText = OffsetDateTime.ofInstant(arrival, ZoneOffset.ofHours(8))
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        return """
                {"flightId":"%s","departureAt":"%s","arrivalAt":"%s",
                 "fares":[%s],"crew":[%s]}
                """.formatted(flightId, departureText, arrivalText, faresJson, crewJson);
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

    private String iso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant);
    }

    private ResultActions expectBadRequest(ResultActions actions) throws Exception {
        return actions.andExpect(status().isBadRequest());
    }

    private ResultActions expectConflict(ResultActions actions) throws Exception {
        return actions.andExpect(status().isConflict());
    }

    private ResultActions expectNotFound(ResultActions actions) throws Exception {
        return actions.andExpect(status().isNotFound());
    }

    private int count(String sql) {
        Integer result = jdbc.queryForObject(sql, Integer.class);
        return result == null ? 0 : result;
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

    private String loginCustomer(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        return login(email, PASSWORD);
    }

    private String loginAdmin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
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
