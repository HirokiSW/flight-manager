package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SchemaConstraintTests {

    private static final UUID MANILA_ID = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID SINGAPORE_ID = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID ECONOMY_ID = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final UUID BUSINESS_ID = UUID.fromString("c0000000-0000-0000-0000-000000000002");

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void removeTestData() {
        // Remove rows created by tests, keeping only rows from V2__seed.sql.
        jdbc.update("DELETE FROM booking_additional_item");
        jdbc.update("DELETE FROM booking_segment");
        jdbc.update("DELETE FROM booking");
        jdbc.update("DELETE FROM passenger");
        jdbc.update("DELETE FROM app_user");
        jdbc.update("DELETE FROM crew_assignment");
        jdbc.update("DELETE FROM crew_member");
        jdbc.update("DELETE FROM schedule_cabin_class");
        jdbc.update("DELETE FROM flight_schedule");
        jdbc.update("DELETE FROM additional_item WHERE id NOT IN ("
                + "'d0000000-0000-0000-0000-000000000001',"
                + "'d0000000-0000-0000-0000-000000000002',"
                + "'d0000000-0000-0000-0000-000000000003')");
        jdbc.update("DELETE FROM flight WHERE id NOT IN ("
                + "'b0000000-0000-0000-0000-000000000001',"
                + "'b0000000-0000-0000-0000-000000000002')");
    }

    @Test
    void allThirteenTablesExist() {
        List<String> tables = jdbc.queryForList(
                """
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                """, String.class);

        assertEquals(13, tables.size());
        assertEquals(Set.of(
                "city", "flight", "flight_schedule", "cabin_class", "schedule_cabin_class",
                "app_user", "crew_member", "crew_assignment", "passenger", "booking",
                "booking_segment", "additional_item", "booking_additional_item"), Set.copyOf(tables));
    }

    @Test
    void crewMemberHasNoUserLink() {
        List<String> columns = jdbc.queryForList(
                """
                SELECT column_name
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'crew_member'
                ORDER BY ordinal_position
                """, String.class);

        assertEquals(List.of("id", "first_name", "last_name"), columns);
    }

    @Test
    void everyForeignKeyHasSupportingIndex() {
        List<String> unindexed = jdbc.queryForList(
                """
                SELECT con.conname
                FROM pg_constraint con
                WHERE con.contype = 'f'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM pg_index i
                      WHERE i.indrelid = con.conrelid
                        AND i.indisvalid
                        AND i.indkey[0] = con.conkey[1]
                  )
                """, String.class);

        assertTrue(unindexed.isEmpty(), "Foreign keys without a supporting index: " + unindexed);
        Integer fkCount = jdbc.queryForObject(
                "SELECT count(*) FROM pg_constraint WHERE contype = 'f'", Integer.class);
        assertEquals(13, fkCount.intValue());
    }

    @Test
    void accountRoleAllowsOnlyCustomerAndAdmin() {
        UUID adminId = insertUser("ADMIN");
        assertEquals("ADMIN", jdbc.queryForObject(
                "SELECT account_role FROM app_user WHERE id = ?", String.class, adminId));
        UUID customerId = insertUser("CUSTOMER");
        assertEquals("CUSTOMER", jdbc.queryForObject(
                "SELECT account_role FROM app_user WHERE id = ?", String.class, customerId));

        assertViolates("ck_app_user_account_role",
                "INSERT INTO app_user (id, email, password_hash, account_role) VALUES (?, ?, 'hash', 'CREW')",
                uid(), uniqueEmail());
    }

    @Test
    void cityAndFlightConstraints() {
        assertViolates("uq_city_name_country",
                "INSERT INTO city (id, name, country, timezone) VALUES (?, 'Manila', 'PH', 'Asia/Manila')",
                uid());
        assertViolates("uq_flight_flight_number",
                "INSERT INTO flight (id, flight_number, origin_city_id, destination_city_id) VALUES (?, 'MA 800', ?, ?)",
                uid(), MANILA_ID, SINGAPORE_ID);
        assertViolates("ck_flight_origin_differs_destination",
                "INSERT INTO flight (id, flight_number, origin_city_id, destination_city_id) VALUES (?, ?, ?, ?)",
                uid(), uniqueFlightNumber(), MANILA_ID, MANILA_ID);
    }

    @Test
    void scheduleConstraints() {
        UUID flightId = insertFlight();
        OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.UTC).plusDays(2);

        assertViolates("ck_flight_schedule_arrival_after_departure",
                "INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at) VALUES (?, ?, ?, ?)",
                uid(), flightId, departure, departure);
        assertViolates("ck_flight_schedule_arrival_after_departure",
                "INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at) VALUES (?, ?, ?, ?)",
                uid(), flightId, departure, departure.minusMinutes(1));

        UUID scheduleId = insertSchedule(flightId);
        OffsetDateTime savedDeparture = jdbc.queryForObject(
                "SELECT departure_at FROM flight_schedule WHERE id = ?", OffsetDateTime.class, scheduleId);
        assertViolates("uq_flight_schedule_flight_departure",
                "INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at) VALUES (?, ?, ?, ?)",
                uid(), flightId, savedDeparture, savedDeparture.plusHours(3));

        assertViolates("ck_schedule_cabin_class_fare_price_non_negative",
                "INSERT INTO schedule_cabin_class (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity) VALUES (?, ?, ?, ?, 10)",
                uid(), scheduleId, BUSINESS_ID, new BigDecimal("-0.01"));
        assertViolates("ck_schedule_cabin_class_seat_capacity_positive",
                "INSERT INTO schedule_cabin_class (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity) VALUES (?, ?, ?, 100.00, ?)",
                uid(), scheduleId, BUSINESS_ID, 0);

        insertScheduleCabinClass(scheduleId, ECONOMY_ID, new BigDecimal("1000.00"), 10);
        assertViolates("uq_schedule_cabin_class_schedule_cabin",
                "INSERT INTO schedule_cabin_class (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity) VALUES (?, ?, ?, 100.00, 10)",
                uid(), scheduleId, ECONOMY_ID);
    }

    @Test
    void crewConstraints() {
        UUID scheduleId = insertSchedule(insertFlight());
        UUID crewId = insertCrewMember();

        assertViolates("ck_crew_assignment_assigned_role",
                "INSERT INTO crew_assignment (id, flight_schedule_id, crew_member_id, assigned_role) VALUES (?, ?, ?, 'CAPTAIN')",
                uid(), scheduleId, crewId);

        insertCrewAssignment(scheduleId, crewId, "PILOT");
        assertViolates("uq_crew_assignment_schedule_crew",
                "INSERT INTO crew_assignment (id, flight_schedule_id, crew_member_id, assigned_role) VALUES (?, ?, ?, 'FIRST_OFFICER')",
                uid(), scheduleId, crewId);
    }

    @Test
    void passengerConstraints() {
        UUID userId = insertUser("CUSTOMER");
        assertViolates("ck_passenger_gender",
                """
                INSERT INTO passenger (id, user_id, first_name, last_name, middle_initial, birth_date, gender)
                VALUES (?, ?, 'Ada', 'Lovelace', NULL, ?, 'UNKNOWN')
                """, uid(), userId, Date.valueOf(LocalDate.of(1990, 1, 1)));
    }

    @Test
    void bookingConstraints() {
        UUID passengerId = insertPassenger(insertUser("CUSTOMER"));
        UUID bookingId = insertBooking(passengerId);
        String reference = jdbc.queryForObject(
                "SELECT booking_reference FROM booking WHERE id = ?", String.class, bookingId);

        assertViolates("uq_booking_booking_reference",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, refund_amount) VALUES (?, ?, ?, ?, 'CONFIRMED', 0)",
                uid(), passengerId, reference, now());
        assertViolates("ck_booking_status",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, refund_amount) VALUES (?, ?, ?, ?, 'PENDING', 0)",
                uid(), passengerId, uniqueReference(), now());
        assertViolates("ck_booking_cancelled_state",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, refund_amount) VALUES (?, ?, ?, ?, 'CANCELLED', 0)",
                uid(), passengerId, uniqueReference(), now());
        assertViolates("ck_booking_cancelled_state",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, cancelled_at, refund_amount) VALUES (?, ?, ?, ?, 'CONFIRMED', ?, 0)",
                uid(), passengerId, uniqueReference(), now(), now());
        assertViolates("ck_booking_cancelled_state",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, refund_amount) VALUES (?, ?, ?, ?, 'CONFIRMED', 1.00)",
                uid(), passengerId, uniqueReference(), now());
        assertViolates("ck_booking_refund_amount_non_negative",
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, cancelled_at, refund_amount) VALUES (?, ?, ?, ?, 'CANCELLED', ?, -1.00)",
                uid(), passengerId, uniqueReference(), now(), now());

        jdbc.update(
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, cancelled_at, refund_amount) VALUES (?, ?, ?, ?, 'CANCELLED', ?, ?)",
                uid(), passengerId, uniqueReference(), now(), now(), new BigDecimal("500.00"));
    }

    @Test
    void segmentAndAddOnConstraints() {
        UUID passengerId = insertPassenger(insertUser("CUSTOMER"));
        UUID bookingId = insertBooking(passengerId);
        UUID scheduleId = insertSchedule(insertFlight());
        UUID economyOfferingId = insertScheduleCabinClass(
                scheduleId, ECONOMY_ID, new BigDecimal("2088.00"), 100);
        UUID businessOfferingId = insertScheduleCabinClass(
                scheduleId, BUSINESS_ID, new BigDecimal("4276.00"), 20);

        assertViolates("ck_booking_segment_leg_order_positive",
                "INSERT INTO booking_segment (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost) VALUES (?, ?, ?, 0, 100.00)",
                uid(), bookingId, economyOfferingId);
        assertViolates("ck_booking_segment_segment_cost_non_negative",
                "INSERT INTO booking_segment (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost) VALUES (?, ?, ?, 1, -0.01)",
                uid(), bookingId, economyOfferingId);

        insertSegment(bookingId, economyOfferingId, 1, new BigDecimal("2088.00"));
        assertViolates("uq_booking_segment_booking_leg_order",
                "INSERT INTO booking_segment (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost) VALUES (?, ?, ?, 1, 100.00)",
                uid(), bookingId, businessOfferingId);
        assertViolates("uq_booking_segment_booking_schedule_cabin",
                "INSERT INTO booking_segment (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost) VALUES (?, ?, ?, 2, 100.00)",
                uid(), bookingId, economyOfferingId);

        UUID itemId = insertItem(new BigDecimal("237.00"));
        String description = jdbc.queryForObject(
                "SELECT description FROM additional_item WHERE id = ?", String.class, itemId);
        assertViolates("uq_additional_item_description",
                "INSERT INTO additional_item (id, description, unit_price, is_active) VALUES (?, ?, 100.00, true)",
                uid(), description);
        assertViolates("ck_additional_item_unit_price_non_negative",
                "INSERT INTO additional_item (id, description, unit_price, is_active) VALUES (?, ?, -0.01, true)",
                uid(), "Item " + uid());

        assertViolates("ck_booking_additional_item_quantity_positive",
                "INSERT INTO booking_additional_item (id, booking_id, additional_item_id, quantity, unit_price_at_booking) VALUES (?, ?, ?, 0, 237.00)",
                uid(), bookingId, itemId);
        assertViolates("ck_booking_additional_item_unit_price_non_negative",
                "INSERT INTO booking_additional_item (id, booking_id, additional_item_id, quantity, unit_price_at_booking) VALUES (?, ?, ?, 1, -0.01)",
                uid(), bookingId, itemId);

        insertBookingItem(bookingId, itemId, 2, new BigDecimal("237.00"));
        assertViolates("uq_booking_additional_item_booking_item",
                "INSERT INTO booking_additional_item (id, booking_id, additional_item_id, quantity, unit_price_at_booking) VALUES (?, ?, ?, 1, 237.00)",
                uid(), bookingId, itemId);
    }

    @Test
    void cascadeDeletes() {
        UUID scheduleId = insertSchedule(insertFlight());
        UUID offeringId = insertScheduleCabinClass(
                scheduleId, ECONOMY_ID, new BigDecimal("1000.00"), 10);
        UUID crewId = insertCrewMember();
        insertCrewAssignment(scheduleId, crewId, "PILOT");

        jdbc.update("DELETE FROM flight_schedule WHERE id = ?", scheduleId);
        assertEquals(0, count("schedule_cabin_class", "id", offeringId));
        assertEquals(0, count("crew_assignment", "flight_schedule_id", scheduleId));

        UUID passengerId = insertPassenger(insertUser("CUSTOMER"));
        UUID bookingId = insertBooking(passengerId);
        UUID otherScheduleId = insertSchedule(insertFlight());
        UUID otherOfferingId = insertScheduleCabinClass(
                otherScheduleId, ECONOMY_ID, new BigDecimal("1000.00"), 10);
        insertSegment(bookingId, otherOfferingId, 1, new BigDecimal("1000.00"));
        UUID itemId = insertItem(new BigDecimal("208.00"));
        insertBookingItem(bookingId, itemId, 1, new BigDecimal("208.00"));

        jdbc.update("DELETE FROM booking WHERE id = ?", bookingId);
        assertEquals(0, count("booking_segment", "booking_id", bookingId));
        assertEquals(0, count("booking_additional_item", "booking_id", bookingId));

        UUID userId = insertUser("CUSTOMER");
        UUID passengerWithoutBookingId = insertPassenger(userId);
        jdbc.update("DELETE FROM app_user WHERE id = ?", userId);
        assertEquals(0, count("passenger", "id", passengerWithoutBookingId));
    }

    @Test
    void restrictDeletes() {
        UUID flightId = insertFlight();
        UUID scheduleId = insertSchedule(flightId);
        UUID offeringId = insertScheduleCabinClass(
                scheduleId, ECONOMY_ID, new BigDecimal("1000.00"), 10);
        UUID crewId = insertCrewMember();
        insertCrewAssignment(scheduleId, crewId, "PILOT");
        UUID userId = insertUser("CUSTOMER");
        UUID passengerId = insertPassenger(userId);
        UUID bookingId = insertBooking(passengerId);
        insertSegment(bookingId, offeringId, 1, new BigDecimal("1000.00"));
        UUID itemId = insertItem(new BigDecimal("237.00"));
        insertBookingItem(bookingId, itemId, 1, new BigDecimal("237.00"));

        assertViolates("fk_flight_schedule_flight",
                "DELETE FROM flight WHERE id = ?", flightId);
        assertViolates("fk_crew_assignment_crew_member",
                "DELETE FROM crew_member WHERE id = ?", crewId);
        assertViolates("fk_booking_passenger",
                "DELETE FROM passenger WHERE id = ?", passengerId);
        assertViolates("fk_booking_passenger",
                "DELETE FROM app_user WHERE id = ?", userId);
        assertViolates("fk_schedule_cabin_class_cabin_class",
                "DELETE FROM cabin_class WHERE id = ?", ECONOMY_ID);
        assertViolates("fk_booking_segment_schedule_cabin_class",
                "DELETE FROM schedule_cabin_class WHERE id = ?", offeringId);
        assertViolates("fk_booking_segment_schedule_cabin_class",
                "DELETE FROM flight_schedule WHERE id = ?", scheduleId);
        assertViolates("fk_booking_additional_item_item",
                "DELETE FROM additional_item WHERE id = ?", itemId);
    }

    private void assertViolates(String constraintName, String sql, Object... args) {
        DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(sql, args));
        String message = ex.getMostSpecificCause().getMessage();
        assertTrue(message != null && message.contains(constraintName),
                "Expected constraint " + constraintName + " but was: " + message);
    }

    private int count(String table, String column, UUID id) {
        Integer value = jdbc.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, id);
        return value == null ? 0 : value;
    }

    private static UUID uid() {
        return UUID.randomUUID();
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 12);
    }

    private static String uniqueEmail() {
        return "user-" + uid() + "@example.com";
    }

    private static String uniqueFlightNumber() {
        return "T" + shortId();
    }

    private static String uniqueReference() {
        return "REF-" + shortId();
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private UUID insertUser(String role) {
        UUID id = uid();
        jdbc.update("INSERT INTO app_user (id, email, password_hash, account_role) VALUES (?, ?, 'hash', ?)",
                id, uniqueEmail(), role);
        return id;
    }

    private UUID insertPassenger(UUID userId) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO passenger (id, user_id, first_name, last_name, middle_initial, birth_date, gender) VALUES (?, ?, 'Carlito', 'Francisco', 'P', ?, 'MALE')",
                id, userId, Date.valueOf(LocalDate.of(1960, 1, 1)));
        return id;
    }

    private UUID insertFlight() {
        UUID id = uid();
        jdbc.update("INSERT INTO flight (id, flight_number, origin_city_id, destination_city_id) VALUES (?, ?, ?, ?)",
                id, uniqueFlightNumber(), MANILA_ID, SINGAPORE_ID);
        return id;
    }

    private UUID insertSchedule(UUID flightId) {
        UUID id = uid();
        OffsetDateTime departure = now().plusDays(1).plusSeconds(1 + (Math.abs(id.hashCode()) % 1_000_000));
        jdbc.update("INSERT INTO flight_schedule (id, flight_id, departure_at, arrival_at) VALUES (?, ?, ?, ?)",
                id, flightId, departure, departure.plusHours(3));
        return id;
    }

    private UUID insertScheduleCabinClass(UUID scheduleId, UUID cabinClassId,
            BigDecimal farePrice, int seatCapacity) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO schedule_cabin_class (id, flight_schedule_id, cabin_class_id, fare_price, seat_capacity) VALUES (?, ?, ?, ?, ?)",
                id, scheduleId, cabinClassId, farePrice, seatCapacity);
        return id;
    }

    private UUID insertCrewMember() {
        UUID id = uid();
        jdbc.update("INSERT INTO crew_member (id, first_name, last_name) VALUES (?, 'Peter', 'Reyes')", id);
        return id;
    }

    private void insertCrewAssignment(UUID scheduleId, UUID crewId, String role) {
        jdbc.update(
                "INSERT INTO crew_assignment (id, flight_schedule_id, crew_member_id, assigned_role) VALUES (?, ?, ?, ?)",
                uid(), scheduleId, crewId, role);
    }

    private UUID insertBooking(UUID passengerId) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO booking (id, passenger_id, booking_reference, booked_at, status, cancelled_at, refund_amount) VALUES (?, ?, ?, ?, 'CONFIRMED', NULL, 0)",
                id, passengerId, uniqueReference(), now());
        return id;
    }

    private UUID insertSegment(UUID bookingId, UUID offeringId, int legOrder, BigDecimal cost) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO booking_segment (id, booking_id, schedule_cabin_class_id, leg_order, segment_cost) VALUES (?, ?, ?, ?, ?)",
                id, bookingId, offeringId, legOrder, cost);
        return id;
    }

    private UUID insertItem(BigDecimal unitPrice) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO additional_item (id, description, unit_price, is_active) VALUES (?, ?, ?, true)",
                id, "Item " + uid(), unitPrice);
        return id;
    }

    private UUID insertBookingItem(UUID bookingId, UUID itemId, int quantity, BigDecimal unitPrice) {
        UUID id = uid();
        jdbc.update(
                "INSERT INTO booking_additional_item (id, booking_id, additional_item_id, quantity, unit_price_at_booking) VALUES (?, ?, ?, ?, ?)",
                id, bookingId, itemId, quantity, unitPrice);
        return id;
    }
}
