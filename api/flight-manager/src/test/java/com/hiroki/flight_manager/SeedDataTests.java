package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SeedDataTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void citiesAreSeeded() {
        List<Map<String, Object>> cities = jdbc.queryForList(
                "SELECT name, country, timezone FROM city ORDER BY name");

        assertEquals(2, cities.size());
        assertEquals("Manila", cities.get(0).get("name"));
        assertEquals("PH", cities.get(0).get("country"));
        assertEquals("Asia/Manila", cities.get(0).get("timezone"));
        assertEquals("Singapore", cities.get(1).get("name"));
        assertEquals("SG", cities.get(1).get("country"));
        assertEquals("Asia/Singapore", cities.get(1).get("timezone"));
    }

    @Test
    void flightsAreSeeded() {
        List<String> routes = jdbc.queryForList(
                """
                SELECT f.flight_number || ':' || o.name || '->' || d.name
                FROM flight f
                JOIN city o ON o.id = f.origin_city_id
                JOIN city d ON d.id = f.destination_city_id
                ORDER BY f.flight_number
                """, String.class);

        assertEquals(List.of(
                "MA 800:Manila->Singapore",
                "MA 801:Singapore->Manila"), routes);
    }

    @Test
    void cabinClassesAreSeeded() {
        List<String> names = jdbc.queryForList(
                "SELECT name FROM cabin_class ORDER BY name", String.class);

        assertEquals(List.of("BUSINESS", "ECONOMY"), names);
    }

    @Test
    void additionalItemsAreSeeded() {
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT description, unit_price, is_active FROM additional_item ORDER BY description");

        assertEquals(3, items.size());
        assertItem(items.get(0), "Additional baggage allowance (5 kg)", "237.00", true);
        assertItem(items.get(1), "Terminal Fees", "273.00", false);
        assertItem(items.get(2), "Travel Insurance", "208.00", true);
    }

    @Test
    void noSchedulesOrUsersAreSeeded() {
        assertEquals(0, count("flight_schedule"));
        Integer seededUsers = jdbc.queryForObject(
                "SELECT count(*) FROM app_user WHERE email <> ?",
                Integer.class,
                "admin@test.example.com");
        assertEquals(0, seededUsers);
    }

    private static void assertItem(
            Map<String, Object> row, String description, String price, boolean active) {
        assertEquals(description, row.get("description"));
        assertEquals(0, new BigDecimal(price).compareTo((BigDecimal) row.get("unit_price")));
        assertEquals(active, row.get("is_active"));
    }

    private int count(String table) {
        Integer value = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        assertFalse(value == null);
        return value;
    }
}
