package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.time.ZoneId;
import java.time.ZoneOffset;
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

@Import({TestcontainersConfiguration.class, ScheduleSearchApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class ScheduleSearchApiTests {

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
        jdbc.update("DELETE FROM flight WHERE flight_number = 'MA 799'");
        jdbc.update("DELETE FROM crew_member");
        jdbc.update("DELETE FROM app_user WHERE email LIKE '%@test.example.com' AND email <> ?", ADMIN_EMAIL);
    }

    @Test
    void searchIsPublicAndFiltersByOriginAndOptionalDestination() throws Exception {
        String adminToken = loginAdmin();
        String crew1 = createCrew(adminToken, "Peter", "Reyes");
        String crew2 = createCrew(adminToken, "Jose", "Cruz");

        Instant departure = BASE;
        Instant arrival = BASE.plus(Duration.ofHours(3).plusMinutes(30));
        String manilaSchedule = createSchedule(adminToken, FLIGHT_800.toString(), departure, arrival,
                fare(ECONOMY.toString(), "2088.00", 180) + ","
                        + fare(BUSINESS.toString(), "4276.00", 20),
                crew(crew1, "PILOT"));
        String manilaScheduleId = JsonPath.read(manilaSchedule, "$.id");
        String businessFareId = JsonPath.read(manilaSchedule, "$.fares[0].id");
        String economyFareId = JsonPath.read(manilaSchedule, "$.fares[1].id");

        Instant otherDeparture = BASE.plus(Duration.ofHours(1));
        createSchedule(adminToken, FLIGHT_801.toString(), otherDeparture,
                otherDeparture.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew2, "PILOT"));

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(manilaScheduleId))
                .andExpect(jsonPath("$.content[0].flightId").value(FLIGHT_800.toString()))
                .andExpect(jsonPath("$.content[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.content[0].originCityId").value(MANILA.toString()))
                .andExpect(jsonPath("$.content[0].destinationCityId").value(SINGAPORE.toString()))
                .andExpect(jsonPath("$.content[0].departureAt").value(departure.toString()))
                .andExpect(jsonPath("$.content[0].arrivalAt").value(arrival.toString()))
                .andExpect(jsonPath("$.content[0].durationMinutes").value(210))
                .andExpect(jsonPath("$.content[0].crew").doesNotExist())
                .andExpect(jsonPath("$.content[0].fares", hasSize(2)))
                .andExpect(jsonPath("$.content[0].fares[0].id").value(businessFareId))
                .andExpect(jsonPath("$.content[0].fares[0].cabinClassId").value(BUSINESS.toString()))
                .andExpect(jsonPath("$.content[0].fares[0].cabinClassName").value("BUSINESS"))
                .andExpect(jsonPath("$.content[0].fares[0].farePrice").value(4276.0))
                .andExpect(jsonPath("$.content[0].fares[0].seatsLeft").value(20))
                .andExpect(jsonPath("$.content[0].fares[1].id").value(economyFareId))
                .andExpect(jsonPath("$.content[0].fares[1].cabinClassId").value(ECONOMY.toString()))
                .andExpect(jsonPath("$.content[0].fares[1].cabinClassName").value("ECONOMY"))
                .andExpect(jsonPath("$.content[0].fares[1].farePrice").value(2088.0))
                .andExpect(jsonPath("$.content[0].fares[1].seatsLeft").value(180))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", SINGAPORE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(manilaScheduleId));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", SINGAPORE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].flightNumber").value("MA 801"));
    }

    @Test
    void dateFilterUsesOriginTimezoneMidnightToMidnight() throws Exception {
        String adminToken = loginAdmin();
        ZoneId manila = ZoneId.of("Asia/Manila");
        LocalDate targetDate = LocalDate.ofInstant(BASE, manila);
        Instant start = targetDate.atStartOfDay(manila).toInstant();
        Instant lastSecond = targetDate.atTime(23, 59, 59).atZone(manila).toInstant();
        Instant nextMidnight = targetDate.plusDays(1).atStartOfDay(manila).toInstant();
        Instant previousSecond = targetDate.minusDays(1).atTime(23, 59, 59).atZone(manila).toInstant();

        // Midnight in Manila is still the previous day in UTC.
        assertEquals(targetDate.minusDays(1), start.atZone(ZoneOffset.UTC).toLocalDate());

        String crew1 = createCrew(adminToken, "Crew", "One");
        String crew2 = createCrew(adminToken, "Crew", "Two");
        String crew3 = createCrew(adminToken, "Crew", "Three");
        String crew4 = createCrew(adminToken, "Crew", "Four");

        createSchedule(adminToken, FLIGHT_800.toString(), start,
                start.plus(Duration.ofHours(1)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew1, "PILOT"));
        createSchedule(adminToken, FLIGHT_800.toString(), lastSecond,
                lastSecond.plus(Duration.ofHours(1)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew2, "PILOT"));
        createSchedule(adminToken, FLIGHT_800.toString(), nextMidnight,
                nextMidnight.plus(Duration.ofHours(1)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew3, "PILOT"));
        createSchedule(adminToken, FLIGHT_800.toString(), previousSecond,
                previousSecond.plus(Duration.ofHours(1)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew4, "PILOT"));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("date", targetDate.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].departureAt",
                        contains(start.toString(), lastSecond.toString())))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void departedFlightsNeverAppear() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        UUID pastScheduleId = UUID.randomUUID();
        Instant pastDeparture = NOW.minus(Duration.ofHours(2));
        jdbc.update("""
                INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at)
                VALUES (?, ?, ?, ?)
                """, pastScheduleId, FLIGHT_800, Timestamp.from(pastDeparture),
                Timestamp.from(pastDeparture.plus(Duration.ofHours(1))));
        jdbc.update("""
                INSERT INTO schedule_cabin_class
                    (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), pastScheduleId, ECONOMY, new BigDecimal("1000.00"), 10);

        String futureSchedule = createSchedule(adminToken, FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crewId, "PILOT"));
        String futureId = JsonPath.read(futureSchedule, "$.id");

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(futureId));
    }

    @Test
    void soldOutCabinShowsZeroAndCancelledBookingReleasesSeats() throws Exception {
        String adminToken = loginAdmin();
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        String created = createSchedule(adminToken, FLIGHT_800.toString(), BASE,
                BASE.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 1) + ","
                        + fare(BUSINESS.toString(), "4276.00", 2),
                crew(crewId, "PILOT"));
        List<String> fareIds = JsonPath.read(created, "$.fares[*].id");
        List<String> cabinNames = JsonPath.read(created, "$.fares[*].cabinClassName");
        UUID economyFareId = UUID.fromString(fareIds.get(cabinNames.indexOf("ECONOMY")));

        UUID userId = UUID.randomUUID();
        UUID passengerId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app_user (id, email, password_hash, account_role, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, userId, "search-fixture@test.example.com", "hash", "CUSTOMER", Timestamp.from(NOW));
        jdbc.update("""
                INSERT INTO passenger (id, user_id, first_name, last_name, birth_date, gender)
                VALUES (?, ?, ?, ?, ?, ?)
                """, passengerId, userId, "Carlito", "Francisco", LocalDate.of(1960, 1, 1), "MALE");
        jdbc.update("""
                INSERT INTO booking
                    (id, passenger_id, booking_reference, booked_at, status, refund_amount)
                VALUES (?, ?, ?, ?, ?, ?)
                """, bookingId, passengerId, "FM-2026-SRCH1", Timestamp.from(NOW),
                "CONFIRMED", BigDecimal.ZERO);
        jdbc.update("""
                INSERT INTO booking_segment
                    (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), bookingId, economyFareId, 1, new BigDecimal("2088.00"));

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].fares[*].cabinClassName", contains("BUSINESS", "ECONOMY")))
                .andExpect(jsonPath("$.content[0].fares[*].seatsLeft", contains(2, 0)));

        jdbc.update("""
                UPDATE booking
                SET status = 'CANCELLED', cancelled_at = ?, refund_amount = 1044.00
                WHERE id = ?
                """, Timestamp.from(NOW), bookingId);

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fares[*].seatsLeft", contains(2, 1)));
    }

    @Test
    void unknownCityInvalidParametersAndEmptyResults() throws Exception {
        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("destinationCityId", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/schedules/search"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/schedules/search").param("originCityId", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("date", "2027-02-30"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("date", "not-a-date"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void searchIsPagedAndSortedByDepartureAtThenFlightNumber() throws Exception {
        String adminToken = loginAdmin();
        UUID testFlightId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO flight (id, flight_number, origin_city_id, destination_city_id)
                VALUES (?, ?, ?, ?)
                """, testFlightId, "MA 799", MANILA, SINGAPORE);

        String crew1 = createCrew(adminToken, "Crew", "One");
        String crew2 = createCrew(adminToken, "Crew", "Two");
        String crew3 = createCrew(adminToken, "Crew", "Three");

        Instant departure1 = BASE.plus(Duration.ofHours(1));
        Instant departure2 = BASE.plus(Duration.ofHours(2));
        createSchedule(adminToken, FLIGHT_800.toString(), departure1,
                departure1.plus(Duration.ofHours(2)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew1, "PILOT"));
        createSchedule(adminToken, testFlightId.toString(), departure2,
                departure2.plus(Duration.ofHours(2)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew2, "PILOT"));
        createSchedule(adminToken, FLIGHT_800.toString(), departure2,
                departure2.plus(Duration.ofHours(2)),
                fare(ECONOMY.toString(), "2088.00", 180), crew(crew3, "PILOT"));

        mockMvc.perform(get("/api/schedules/search").param("originCityId", MANILA.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[*].departureAt", contains(
                        departure1.toString(), departure2.toString(), departure2.toString())))
                .andExpect(jsonPath("$.content[*].flightNumber", contains("MA 800", "MA 799", "MA 800")))
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/schedules/search")
                        .param("originCityId", MANILA.toString())
                        .param("size", "1000")
                        .param("sort", "departureAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[0].departureAt").value(departure1.toString()));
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
                """.formatted(flightId, departure.toString(), arrival.toString(),
                faresJson, crewJson);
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

    private String loginAdmin() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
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
