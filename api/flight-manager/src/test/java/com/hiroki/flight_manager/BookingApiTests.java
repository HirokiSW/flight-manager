package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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

@Import({TestcontainersConfiguration.class, BookingApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTests {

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
    private static final String REFERENCE_CODE_PATTERN = "[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{5}";
    private static final ZoneId MANILA_ZONE = ZoneId.of("Asia/Manila");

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
    void sampleBookingReturnsFullItineraryAndTotal7319() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("customer@test.example.com");
        String passengerId = createPassenger(customerToken, "Carlito", "Francisco", "P", "1960-01-01", "MALE");

        Instant departure1 = future();
        Instant arrival1 = departure1.plus(Duration.ofHours(3).plusMinutes(15));
        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(), departure1, arrival1,
                fare(ECONOMY.toString(), "2088.00", 180), crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String schedule1Id = JsonPath.read(schedule1, "$.id");
        String leg1FareId = fareIdFor(schedule1, "ECONOMY");

        Instant departure2 = arrival1.plus(Duration.ofHours(16).plusMinutes(25));
        Instant arrival2 = departure2.plus(Duration.ofHours(3).plusMinutes(30));
        String schedule2 = createSchedule(adminToken, FLIGHT_800.toString(), departure2, arrival2,
                fare(BUSINESS.toString(), "4276.00", 20),
                crew(createCrew(adminToken, "Jose", "Cruz"), "FIRST_OFFICER"));
        String schedule2Id = JsonPath.read(schedule2, "$.id");
        String leg2FareId = fareIdFor(schedule2, "BUSINESS");

        String body = bookingBody(passengerId, List.of(leg1FareId, leg2FareId), "["
                + addOn(INSURANCE.toString(), 1) + ","
                + addOn(BAGGAGE.toString(), 2) + ","
                + addOn(TERMINAL_FEES.toString(), 1) + "]");

        String created = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.passenger.id").value(passengerId))
                .andExpect(jsonPath("$.passenger.firstName").value("Carlito"))
                .andExpect(jsonPath("$.passenger.lastName").value("Francisco"))
                .andExpect(jsonPath("$.passenger.middleInitial").value("P"))
                .andExpect(jsonPath("$.passenger.birthDate").value("1960-01-01"))
                .andExpect(jsonPath("$.passenger.gender").value("MALE"))
                .andExpect(jsonPath("$.legs", hasSize(2)))
                .andExpect(jsonPath("$.legs[0].legOrder").value(1))
                .andExpect(jsonPath("$.legs[0].scheduleCabinClassId").value(leg1FareId))
                .andExpect(jsonPath("$.legs[0].flightScheduleId").value(schedule1Id))
                .andExpect(jsonPath("$.legs[0].flightNumber").value("MA 801"))
                .andExpect(jsonPath("$.legs[0].cabinClassId").value(ECONOMY.toString()))
                .andExpect(jsonPath("$.legs[0].cabinClassName").value("ECONOMY"))
                .andExpect(jsonPath("$.legs[0].originCityId").value(SINGAPORE.toString()))
                .andExpect(jsonPath("$.legs[0].destinationCityId").value(MANILA.toString()))
                .andExpect(jsonPath("$.legs[0].departureAt").value(departure1.toString()))
                .andExpect(jsonPath("$.legs[0].arrivalAt").value(arrival1.toString()))
                .andExpect(jsonPath("$.legs[0].segmentCost").value(2088.0))
                .andExpect(jsonPath("$.legs[1].legOrder").value(2))
                .andExpect(jsonPath("$.legs[1].scheduleCabinClassId").value(leg2FareId))
                .andExpect(jsonPath("$.legs[1].flightScheduleId").value(schedule2Id))
                .andExpect(jsonPath("$.legs[1].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.legs[1].cabinClassId").value(BUSINESS.toString()))
                .andExpect(jsonPath("$.legs[1].cabinClassName").value("BUSINESS"))
                .andExpect(jsonPath("$.legs[1].originCityId").value(MANILA.toString()))
                .andExpect(jsonPath("$.legs[1].destinationCityId").value(SINGAPORE.toString()))
                .andExpect(jsonPath("$.legs[1].departureAt").value(departure2.toString()))
                .andExpect(jsonPath("$.legs[1].arrivalAt").value(arrival2.toString()))
                .andExpect(jsonPath("$.legs[1].segmentCost").value(4276.0))
                .andExpect(jsonPath("$.addOns", hasSize(3)))
                .andExpect(jsonPath("$.addOns[*].description", contains(
                        "Additional baggage allowance (5 kg)", "Terminal Fees", "Travel Insurance")))
                .andExpect(jsonPath("$.addOns[0].additionalItemId").value(BAGGAGE.toString()))
                .andExpect(jsonPath("$.addOns[0].quantity").value(2))
                .andExpect(jsonPath("$.addOns[0].unitPriceAtBooking").value(237.0))
                .andExpect(jsonPath("$.addOns[0].lineTotal").value(474.0))
                .andExpect(jsonPath("$.addOns[1].additionalItemId").value(TERMINAL_FEES.toString()))
                .andExpect(jsonPath("$.addOns[1].quantity").value(1))
                .andExpect(jsonPath("$.addOns[1].unitPriceAtBooking").value(273.0))
                .andExpect(jsonPath("$.addOns[1].lineTotal").value(273.0))
                .andExpect(jsonPath("$.addOns[2].additionalItemId").value(INSURANCE.toString()))
                .andExpect(jsonPath("$.addOns[2].quantity").value(1))
                .andExpect(jsonPath("$.addOns[2].unitPriceAtBooking").value(208.0))
                .andExpect(jsonPath("$.addOns[2].lineTotal").value(208.0))
                .andExpect(jsonPath("$.totalCost").value(7319.0))
                .andExpect(jsonPath("$.bookedAt").value(CLOCK.instant().toString()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.refundAmount").value(0.0))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String id = JsonPath.read(created, "$.id");
        String reference = JsonPath.read(created, "$.reference");
        int year = LocalDate.ofInstant(CLOCK.instant(), MANILA_ZONE).getYear();
        assertTrue(reference.matches("FM-" + year + "-" + REFERENCE_CODE_PATTERN),
                "Unexpected reference: " + reference);

        mockMvc.perform(get("/api/bookings/" + id)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.reference").value(reference))
                .andExpect(jsonPath("$.legs", hasSize(2)))
                .andExpect(jsonPath("$.addOns", hasSize(3)))
                .andExpect(jsonPath("$.totalCost").value(7319.0));

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].reference").value(reference));

        assertEquals(1, count("SELECT count(*) FROM booking"));
        assertEquals(2, count("SELECT count(*) FROM booking_segment WHERE booking_id = '" + id + "'"));
        assertEquals(3, count("SELECT count(*) FROM booking_additional_item WHERE booking_id = '" + id + "'"));
        assertEquals(reference, jdbc.queryForObject(
                "SELECT booking_reference FROM booking WHERE id = ?", String.class, UUID.fromString(id)));
        assertEquals(0, new BigDecimal("474.00").compareTo(jdbc.queryForObject(
                "SELECT (quantity * unit_price_at_booking) FROM booking_additional_item "
                        + "WHERE booking_id = ? AND additional_item_id = ?",
                BigDecimal.class, UUID.fromString(id), BAGGAGE)));
    }

    @Test
    void bookingUsesDatabasePricesAndSnapshotsSurviveLaterChanges() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("snapshot@test.example.com");
        String passengerId = createPassenger(customerToken, "Carlito", "Francisco", "", "1960-01-01", "MALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 5),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");

        String first = createBooking(customerToken, passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 1) + "]");
        String firstId = JsonPath.read(first, "$.id");
        mockMvc.perform(get("/api/bookings/" + firstId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs[0].segmentCost").value(2088.0))
                .andExpect(jsonPath("$.addOns[0].unitPriceAtBooking").value(208.0))
                .andExpect(jsonPath("$.addOns[0].lineTotal").value(208.0))
                .andExpect(jsonPath("$.totalCost").value(2296.0));

        jdbc.update("UPDATE schedule_cabin_class SET fare_price = 2500.50 WHERE id = ?",
                UUID.fromString(fareId));
        jdbc.update("UPDATE additional_item SET unit_price = 300.25 WHERE id = ?", INSURANCE);

        mockMvc.perform(get("/api/bookings/" + firstId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs[0].segmentCost").value(2088.0))
                .andExpect(jsonPath("$.addOns[0].unitPriceAtBooking").value(208.0))
                .andExpect(jsonPath("$.addOns[0].lineTotal").value(208.0))
                .andExpect(jsonPath("$.totalCost").value(2296.0));

        String second = createBooking(customerToken, passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 1) + "]");
        assertEquals(0, new BigDecimal("2800.75").compareTo(
                new BigDecimal(JsonPath.read(second, "$.totalCost").toString())));
        String secondId = JsonPath.read(second, "$.id");
        assertEquals(0, new BigDecimal("2088.00").compareTo(jdbc.queryForObject(
                "SELECT segment_cost FROM booking_segment WHERE booking_id = ?",
                BigDecimal.class, UUID.fromString(firstId))));
        assertEquals(0, new BigDecimal("208.00").compareTo(jdbc.queryForObject(
                "SELECT unit_price_at_booking FROM booking_additional_item WHERE booking_id = ?",
                BigDecimal.class, UUID.fromString(firstId))));
        assertEquals(0, new BigDecimal("2500.50").compareTo(jdbc.queryForObject(
                "SELECT segment_cost FROM booking_segment WHERE booking_id = ?",
                BigDecimal.class, UUID.fromString(secondId))));
    }

    @Test
    void validatesRequestShapeAndInputsAndSavesNothingOnFailure() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("validation@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe", "", "1990-01-01", "FEMALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 20),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");
        String unknownId = UUID.randomUUID().toString();

        expectBookingBadRequest(customerToken, bookingBody(null, List.of(fareId), null))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(), null))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, """
                        {"passengerId":"%s"}
                        """.formatted(passengerId))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, """
                        {"passengerId":"%s","legs":[null]}
                        """.formatted(passengerId))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, """
                        {"passengerId":"%s","legs":["%s"],"addOns":[null]}
                        """.formatted(passengerId, fareId))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 0) + "]"))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 11) + "]"))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(fareId),
                "[{\"itemId\":\"" + INSURANCE + "\"}]"))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        expectBookingBadRequest(customerToken, "{not valid json")
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
        expectBookingBadRequest(customerToken, bookingBody("not-a-uuid", List.of(fareId), null))
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of("not-a-uuid"), null))
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(unknownId), null))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(fareId),
                "[" + addOn(unknownId, 1) + "]"))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
        expectBookingBadRequest(customerToken, bookingBody(passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 1) + "," + addOn(INSURANCE.toString(), 2) + "]"))
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        assertEquals(0, count("SELECT count(*) FROM booking"));
        assertEquals(0, count("SELECT count(*) FROM booking_segment"));
        assertEquals(0, count("SELECT count(*) FROM booking_additional_item"));

        jdbc.update("UPDATE additional_item SET is_active = false WHERE id = ?", INSURANCE);
        expectBookingConflict(customerToken, bookingBody(passengerId, List.of(fareId),
                "[" + addOn(INSURANCE.toString(), 1) + "]"))
                .andExpect(jsonPath("$.error").value("ADDON_INACTIVE"));
        assertEquals(0, count("SELECT count(*) FROM booking"));
        jdbc.update("UPDATE additional_item SET is_active = true WHERE id = ?", INSURANCE);

        expectBookingNotFound(customerToken, bookingBody(UUID.randomUUID().toString(),
                List.of(fareId), null))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        assertEquals(0, count("SELECT count(*) FROM booking"));
    }

    @Test
    void addOnsAreOptionalAndQuantityBoundariesAreAccepted() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("addons@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe", "", "1990-01-01", "FEMALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fareId), null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addOns", hasSize(0)))
                .andExpect(jsonPath("$.totalCost").value(2088.0));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fareId), "null")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addOns", hasSize(0)));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fareId), "[]")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addOns", hasSize(0)));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fareId),
                                "[" + addOn(INSURANCE.toString(), 10) + "]")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addOns[0].quantity").value(10))
                .andExpect(jsonPath("$.addOns[0].lineTotal").value(2080.0))
                .andExpect(jsonPath("$.totalCost").value(4168.0));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(passengerId, List.of(fareId),
                                "[" + addOn(INSURANCE.toString(), 1) + "]")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addOns[0].quantity").value(1))
                .andExpect(jsonPath("$.addOns[0].lineTotal").value(208.0))
                .andExpect(jsonPath("$.totalCost").value(2296.0));

        assertEquals(5, count("SELECT count(*) FROM booking"));
    }

    @Test
    void itineraryBusinessRulesReturn409AndFailedBookingSavesNothing() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("itinerary@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe", "", "1990-01-01", "FEMALE");
        String crewId = createCrew(adminToken, "Peter", "Reyes");

        Instant departure1 = future();
        Instant arrival1 = departure1.plus(Duration.ofHours(3));
        String schedule1 = createSchedule(adminToken, FLIGHT_801.toString(), departure1, arrival1,
                fare(ECONOMY.toString(), "2088.00", 20) + "," + fare(BUSINESS.toString(), "4276.00", 20),
                crew(crewId, "PILOT"));
        String economyFare1 = fareIdFor(schedule1, "ECONOMY");
        String businessFare1 = fareIdFor(schedule1, "BUSINESS");

        String schedule2 = createSchedule(adminToken, FLIGHT_800.toString(),
                arrival1.plus(Duration.ofMinutes(60)), arrival1.plus(Duration.ofMinutes(60))
                        .plus(Duration.ofHours(3)),
                fare(BUSINESS.toString(), "4276.00", 20),
                crew(createCrew(adminToken, "Jose", "Cruz"), "FIRST_OFFICER"));
        String fare2 = fareIdFor(schedule2, "BUSINESS");

        String schedule3 = createSchedule(adminToken, FLIGHT_801.toString(),
                arrival1.plus(Duration.ofHours(2)), arrival1.plus(Duration.ofHours(5)),
                fare(ECONOMY.toString(), "2088.00", 20),
                crew(createCrew(adminToken, "Maria", "Ramos"), "FLIGHT_ATTENDANT"));
        String fare3 = fareIdFor(schedule3, "ECONOMY");

        String schedule4 = createSchedule(adminToken, FLIGHT_800.toString(),
                arrival1.plus(Duration.ofMinutes(59)), arrival1.plus(Duration.ofMinutes(59))
                        .plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 20),
                crew(createCrew(adminToken, "Ana", "Lopez"), "PILOT"));
        String fare4 = fareIdFor(schedule4, "ECONOMY");

        expectBookingConflict(customerToken, bookingBody(passengerId,
                List.of(economyFare1, businessFare1), null))
                .andExpect(jsonPath("$.error").value("DUPLICATE_SCHEDULE"));

        expectBookingConflict(customerToken, bookingBody(passengerId,
                List.of(economyFare1, fare3), null))
                .andExpect(jsonPath("$.error").value("CITY_CONTINUITY"));

        expectBookingConflict(customerToken, bookingBody(passengerId,
                List.of(economyFare1, fare4), null))
                .andExpect(jsonPath("$.error").value("LAYOVER_TOO_SHORT"));

        UUID departedScheduleId = UUID.randomUUID();
        UUID departedFareId = UUID.randomUUID();
        Instant now = CLOCK.instant();
        jdbc.update("""
                INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at)
                VALUES (?, ?, ?, ?)
                """, departedScheduleId, FLIGHT_801, Timestamp.from(now),
                Timestamp.from(now.plus(Duration.ofHours(2))));
        jdbc.update("""
                INSERT INTO schedule_cabin_class
                    (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity)
                VALUES (?, ?, ?, ?, ?)
                """, departedFareId, departedScheduleId, ECONOMY, new BigDecimal("2088.00"), 10);
        expectBookingConflict(customerToken, bookingBody(passengerId,
                List.of(departedFareId.toString()), null))
                .andExpect(jsonPath("$.error").value("FLIGHT_DEPARTED"));

        jdbc.update("UPDATE additional_item SET is_active = false WHERE id = ?", TERMINAL_FEES);
        expectBookingConflict(customerToken, bookingBody(passengerId, List.of(economyFare1),
                "[" + addOn(TERMINAL_FEES.toString(), 1) + "]"))
                .andExpect(jsonPath("$.error").value("ADDON_INACTIVE"));
        jdbc.update("UPDATE additional_item SET is_active = true WHERE id = ?", TERMINAL_FEES);

        assertEquals(0, count("SELECT count(*) FROM booking"));
        assertEquals(0, count("SELECT count(*) FROM booking_segment"));
        assertEquals(0, count("SELECT count(*) FROM booking_additional_item"));

        String valid = createBooking(customerToken, passengerId, List.of(economyFare1, fare2), null);
        mockMvc.perform(get("/api/bookings/" + JsonPath.read(valid, "$.id"))
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legs", hasSize(2)))
                .andExpect(jsonPath("$.legs[0].legOrder").value(1))
                .andExpect(jsonPath("$.legs[1].legOrder").value(2))
                .andExpect(jsonPath("$.totalCost").value(6364.0));
        assertEquals(1, count("SELECT count(*) FROM booking"));
        assertEquals(2, count("SELECT count(*) FROM booking_segment"));
    }

    @Test
    void capacityLimitsConfirmedBookingsAndCancelledBookingsReleaseSeats() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("capacity@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe", "", "1990-01-01", "FEMALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 1) + "," + fare(BUSINESS.toString(), "4276.00", 1),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String economyFareId = fareIdFor(schedule, "ECONOMY");
        String businessFareId = fareIdFor(schedule, "BUSINESS");

        String economyBooking = createBooking(customerToken, passengerId, List.of(economyFareId), null);
        String economyBookingId = JsonPath.read(economyBooking, "$.id");

        expectBookingConflict(customerToken, bookingBody(passengerId, List.of(economyFareId), null))
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_CAPACITY"));
        assertEquals(1, count("SELECT count(*) FROM booking"));

        createBooking(customerToken, passengerId, List.of(businessFareId), null);
        assertEquals(2, count("SELECT count(*) FROM booking"));

        jdbc.update("""
                UPDATE booking
                SET status = 'CANCELLED', cancelled_at = now(), refund_amount = 0.00
                WHERE id = ?
                """, UUID.fromString(economyBookingId));
        String rebooked = createBooking(customerToken, passengerId, List.of(economyFareId), null);
        assertEquals(0, new BigDecimal("2088.00").compareTo(
                new BigDecimal(JsonPath.read(rebooked, "$.totalCost").toString())));
        assertEquals(3, count("SELECT count(*) FROM booking"));
    }

    @Test
    void deletingPassengerWithBookingsIsRejectedWith409() throws Exception {
        String adminToken = loginAdmin();
        String customerToken = loginCustomer("delete@test.example.com");
        String passengerId = createPassenger(customerToken, "Jane", "Doe", "", "1990-01-01", "FEMALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");
        String bookingId = JsonPath.read(
                createBooking(customerToken, passengerId, List.of(fareId), null), "$.id");

        mockMvc.perform(delete("/api/passengers/" + passengerId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DATA_CONFLICT"));

        assertEquals(1, count("SELECT count(*) FROM passenger WHERE id = '" + passengerId + "'"));
        assertEquals(1, count("SELECT count(*) FROM booking WHERE id = '" + bookingId + "'"));
    }

    @Test
    void accessControlOwnershipAndRoles() throws Exception {
        String adminToken = loginAdmin();
        String aliceToken = loginCustomer("alice@test.example.com");
        String bobToken = loginCustomer("bob@test.example.com");
        String alicePassengerId = createPassenger(aliceToken, "Alice", "Smith", "", "1990-01-01", "FEMALE");
        String bobPassengerId = createPassenger(bobToken, "Bob", "Jones", "", "1985-05-05", "MALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(alicePassengerId, List.of(fareId), null)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        String created = createBooking(aliceToken, alicePassengerId, List.of(fareId), null);
        String bookingId = JsonPath.read(created, "$.id");

        expectBookingNotFound(bobToken, bookingBody(alicePassengerId, List.of(fareId), null))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(bookingId));
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody(bobPassengerId, List.of(fareId), null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(bookingId));
        mockMvc.perform(get("/api/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId));

        mockMvc.perform(get("/api/bookings/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/not-a-uuid")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listSupportsPagingSortingAndAdminFilters() throws Exception {
        String adminToken = loginAdmin();
        String aliceToken = loginCustomer("list-alice@test.example.com");
        String bobToken = loginCustomer("list-bob@test.example.com");
        String alicePassenger1 = createPassenger(aliceToken, "Alice", "One", "", "1990-01-01", "FEMALE");
        String alicePassenger2 = createPassenger(aliceToken, "Alice", "Two", "", "1991-01-01", "FEMALE");
        String bobPassenger = createPassenger(bobToken, "Bob", "One", "", "1985-05-05", "MALE");
        Instant departure = future();
        String schedule = createSchedule(adminToken, FLIGHT_801.toString(), departure,
                departure.plus(Duration.ofHours(3)),
                fare(ECONOMY.toString(), "2088.00", 10),
                crew(createCrew(adminToken, "Peter", "Reyes"), "PILOT"));
        String fareId = fareIdFor(schedule, "ECONOMY");

        String booking1 = JsonPath.read(createBooking(aliceToken, alicePassenger1,
                List.of(fareId), null), "$.id");
        String booking2 = JsonPath.read(createBooking(aliceToken, alicePassenger2,
                List.of(fareId), null), "$.id");
        String booking3 = JsonPath.read(createBooking(bobToken, bobPassenger,
                List.of(fareId), null), "$.id");

        jdbc.update("UPDATE booking SET booked_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2027-03-10T16:00:00Z")), UUID.fromString(booking1));
        jdbc.update("""
                UPDATE booking
                SET booked_at = ?, status = 'CANCELLED', cancelled_at = ?, refund_amount = 1044.00
                WHERE id = ?
                """, Timestamp.from(Instant.parse("2027-03-10T15:59:59Z")),
                Timestamp.from(Instant.parse("2027-03-10T16:30:00Z")), UUID.fromString(booking2));
        jdbc.update("UPDATE booking SET booked_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2027-03-09T12:00:00Z")), UUID.fromString(booking3));

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[*].id", contains(booking1, booking2, booking3)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(get("/api/bookings")
                        .param("page", "1")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/bookings")
                        .param("size", "1000")
                        .param("sort", "bookedAt,asc")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[*].id", contains(booking1, booking2, booking3)));

        mockMvc.perform(get("/api/bookings")
                        .param("passengerId", alicePassenger2)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking2))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[0].cancelledAt")
                        .value("2027-03-10T16:30:00Z"))
                .andExpect(jsonPath("$.content[0].refundAmount").value(1044.0));

        mockMvc.perform(get("/api/bookings")
                        .param("status", "CONFIRMED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(booking1, booking3)));
        mockMvc.perform(get("/api/bookings")
                        .param("status", "CANCELLED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking2));

        mockMvc.perform(get("/api/bookings")
                        .param("date", "2027-03-11")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking1));
        mockMvc.perform(get("/api/bookings")
                        .param("date", "2027-03-10")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking2));
        mockMvc.perform(get("/api/bookings")
                        .param("passengerId", alicePassenger1)
                        .param("status", "CONFIRMED")
                        .param("date", "2027-03-11")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking1));

        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(booking1, booking2)));
        mockMvc.perform(get("/api/bookings")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking3));
        mockMvc.perform(get("/api/bookings")
                        .param("passengerId", bobPassenger)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/bookings")
                        .param("status", "CANCELLED")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking2));
        mockMvc.perform(get("/api/bookings")
                        .param("date", "2027-03-11")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(booking1));

        mockMvc.perform(get("/api/bookings")
                        .param("status", "UNKNOWN")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/bookings")
                        .param("date", "not-a-date")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/bookings")
                        .param("passengerId", "not-a-uuid")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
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

    private org.springframework.test.web.servlet.ResultActions expectBookingBadRequest(
            String token, String body) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.ResultActions expectBookingConflict(
            String token, String body) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    private org.springframework.test.web.servlet.ResultActions expectBookingNotFound(
            String token, String body) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    private String bookingBody(String passengerId, List<String> legIds, String addOnsJson) {
        String legs = legIds.stream()
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(","));
        String passengerValue = passengerId == null ? "null" : "\"" + passengerId + "\"";
        String addOnsPart = addOnsJson == null ? "" : ",\"addOns\":" + addOnsJson;
        return "{\"passengerId\":%s,\"legs\":[%s]%s}".formatted(passengerValue, legs, addOnsPart);
    }

    private String addOn(String itemId, int quantity) {
        return "{\"itemId\":\"%s\",\"quantity\":%d}".formatted(itemId, quantity);
    }

    private String createPassenger(
            String token,
            String firstName,
            String lastName,
            String middleInitial,
            String birthDate,
            String gender
    ) throws Exception {
        String body = mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"%s","lastName":"%s","middleInitial":"%s",
                                 "birthDate":"%s","gender":"%s"}
                                """.formatted(firstName, lastName, middleInitial, birthDate, gender)))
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
                """.formatted(flightId, departure.toString(), arrival.toString(), faresJson, crewJson);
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

    private Instant future() {
        return CLOCK.instant().plus(30, ChronoUnit.DAYS);
    }

    private int count(String sql) {
        Integer result = jdbc.queryForObject(sql, Integer.class);
        return result == null ? 0 : result;
    }

    private String loginAdmin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private String loginCustomer(String email) throws Exception {
        register(email);
        return login(email, PASSWORD);
    }

    private String register(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        return email;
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
