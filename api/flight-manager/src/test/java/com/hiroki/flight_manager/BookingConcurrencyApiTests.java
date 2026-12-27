package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.config.AdminBootstrap;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

@Import({TestcontainersConfiguration.class, BookingConcurrencyApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class BookingConcurrencyApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";

    private static final UUID FLIGHT_800 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    private static final UUID FLIGHT_801 = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    private static final UUID ECONOMY = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID BAGGAGE = UUID.fromString("d0000000-0000-0000-0000-000000000001");
    private static final UUID TERMINAL_FEES = UUID.fromString("d0000000-0000-0000-0000-000000000002");
    private static final UUID INSURANCE = UUID.fromString("d0000000-0000-0000-0000-000000000003");

    private static final MutableClock CLOCK = new MutableClock(
            Instant.now().truncatedTo(ChronoUnit.SECONDS));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @BeforeEach
    void setUp() {
        CLOCK.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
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
    void twoConcurrentBookingsForLastSeatOnlyOneSucceeds() throws Exception {
        String adminToken = loginAdmin();
        String aliceToken = loginCustomer("alice@test.example.com");
        String bobToken = loginCustomer("bob@test.example.com");
        String alicePassenger = createPassenger(aliceToken, "Alice", "Smith");
        String bobPassenger = createPassenger(bobToken, "Bob", "Jones");
        Instant departure = CLOCK.instant().plus(Duration.ofDays(30));
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 1),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule);

        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<Integer> aliceBooking = bookingCall(barrier, aliceToken, alicePassenger, fareId);
        Callable<Integer> bobBooking = bookingCall(barrier, bobToken, bobPassenger, fareId);

        List<Integer> statuses = runConcurrently(aliceBooking, bobBooking);
        assertEquals(1, statuses.stream().filter(s -> s == 201).count());
        assertEquals(1, statuses.stream().filter(s -> s == 409).count());
        assertEquals(1, count("SELECT count(*) FROM booking"));
        assertEquals(1, count("SELECT count(*) FROM booking_segment"));
    }

    @Test
    void twoConcurrentCancelsOnlyOneSucceeds() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("cancel@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        Instant departure = CLOCK.instant().plus(Duration.ofDays(30));
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 5),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule);
        String bookingId = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fareId)), "$.id");

        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<Integer> cancel = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                            .header("Authorization", "Bearer " + customerToken))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        List<Integer> statuses = runConcurrently(cancel, cancel);
        assertEquals(1, statuses.stream().filter(s -> s == 200).count());
        assertEquals(1, statuses.stream().filter(s -> s == 409).count());
        assertEquals(1, count("SELECT count(*) FROM booking WHERE id = '" + bookingId
                + "' AND status = 'CANCELLED' AND refund_amount = 2088.00 "
                + "AND cancelled_at IS NOT NULL"));
    }

    @Test
    void concurrentScheduleDeleteAndBookingIsSafe() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("race@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        String crewId = createCrew(adminToken, "Peter", "Reyes");
        Instant base = CLOCK.instant().plus(Duration.ofDays(30));

        for (int i = 0; i < 5; i++) {
            Instant departure = base.plus(Duration.ofDays(i));
            String scheduleResponse = createSchedule(adminToken, FLIGHT_801.toString(),
                    departure, departure.plus(Duration.ofHours(3)),
                    fare(ECONOMY.toString(), "2088.00", 5), crew(crewId, "PILOT"));
            String scheduleId = JsonPath.read(scheduleResponse, "$.id");
            String fareId = fareIdFor(scheduleResponse);

            CyclicBarrier barrier = new CyclicBarrier(2);
            Callable<Integer> deleteCall = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(delete("/api/schedules/" + scheduleId)
                                .header("Authorization", "Bearer " + adminToken))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            };
            Callable<Integer> bookCall = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/bookings")
                                .header("Authorization", "Bearer " + customerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(bookingBody(passengerId, fareId)))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            };

            List<Integer> statuses = runConcurrently(deleteCall, bookCall);
            int deleteStatus = statuses.get(0);
            int bookStatus = statuses.get(1);
            boolean bookingWon = deleteStatus == 409 && bookStatus == 201;
            boolean deleteWon = deleteStatus == 204 && bookStatus == 400;
            assertTrue(bookingWon || deleteWon,
                    "Unexpected race outcome: delete=" + deleteStatus + ", book=" + bookStatus);

            String scheduleCount = "SELECT count(*) FROM flight_schedule WHERE id = '"
                    + scheduleId + "'";
            String bookingCount = "SELECT count(*) FROM booking_segment bs "
                    + "JOIN schedule_cabin_class scc ON scc.id = bs.schedule_cabin_class_id "
                    + "WHERE scc.flight_schedule_id = '" + scheduleId + "'";
            if (bookingWon) {
                assertEquals(1, count(scheduleCount));
                assertEquals(1, count(bookingCount));
            } else {
                assertEquals(0, count(scheduleCount));
                assertEquals(0, count(bookingCount));
            }
        }
    }

    @Test
    void deletingScheduleAfterBookingReturns409InUse() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("inuse@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe");
        Instant departure = CLOCK.instant().plus(Duration.ofDays(30));
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 5),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String scheduleId = JsonPath.read(schedule, "$.id");
        String fareId = fareIdFor(schedule);
        createBooking(customerToken, passengerId, List.of(fareId));

        mockMvc.perform(delete("/api/schedules/" + scheduleId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("SCHEDULE_IN_USE"));
        assertEquals(1, count("SELECT count(*) FROM flight_schedule WHERE id = '" + scheduleId + "'"));
    }

    private Callable<Integer> bookingCall(
            CyclicBarrier barrier,
            String token,
            String passengerId,
            String fareId
    ) {
        return () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/bookings")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(bookingBody(passengerId, fareId)))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };
    }

    private List<Integer> runConcurrently(Callable<Integer> first, Callable<Integer> second)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> futures = executor.invokeAll(List.of(first, second));
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                try {
                    statuses.add(future.get());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }

    private String createBooking(String token, String passengerId, List<String> legIds)
            throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, legIds.get(0))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private String bookingBody(String passengerId, String... legIds) {
        String legs = java.util.Arrays.stream(legIds)
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(","));
        return "{\"passengerId\":\"%s\",\"legs\":[%s]}".formatted(passengerId, legs);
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
