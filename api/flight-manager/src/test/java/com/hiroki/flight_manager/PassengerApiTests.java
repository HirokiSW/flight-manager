package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import java.time.Instant;
import java.time.LocalDate;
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

@Import({TestcontainersConfiguration.class, PassengerApiTests.ClockConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class PassengerApiTests {

    private static final String PASSWORD = "password123";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";
    // 2027-01-11 00:00 in Asia/Manila (still 2027-01-10 in UTC).
    private static final Instant BASE = Instant.parse("2027-01-10T16:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @BeforeEach
    void ensureAdmin() {
        CLOCK.setInstant(BASE);
        adminBootstrap.run(null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM app_user WHERE email LIKE '%@test.example.com' AND email <> ?", ADMIN_EMAIL);
    }

    @Test
    void customerCanCreateReadUpdateAndDeleteOwnPassenger() throws Exception {
        String userId = register("owner@test.example.com");
        String token = login("owner@test.example.com");

        String created = mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"%s","firstName":"  Carlito ","lastName":" Francisco ","middleInitial":"  P ",
                                 "birthDate":"1960-01-01","gender":"MALE"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.firstName").value("Carlito"))
                .andExpect(jsonPath("$.lastName").value("Francisco"))
                .andExpect(jsonPath("$.middleInitial").value("P"))
                .andExpect(jsonPath("$.birthDate").value("1960-01-01"))
                .andExpect(jsonPath("$.gender").value("MALE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(created, "$.id");

        mockMvc.perform(get("/api/passengers/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.userId").value(userId));

        mockMvc.perform(get("/api/passengers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(id));

        mockMvc.perform(put("/api/passengers/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Carlito","lastName":"Reyes","middleInitial":"   ",
                                 "birthDate":"1961-02-03","gender":"PREFER_NOT_TO_SAY"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Carlito"))
                .andExpect(jsonPath("$.lastName").value("Reyes"))
                .andExpect(jsonPath("$.middleInitial").value(nullValue()))
                .andExpect(jsonPath("$.birthDate").value("1961-02-03"))
                .andExpect(jsonPath("$.gender").value("PREFER_NOT_TO_SAY"));

        mockMvc.perform(delete("/api/passengers/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/passengers/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void createValidatesInput() throws Exception {
        String token = loginCustomer("validation@test.example.com");

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"   ","lastName":"Doe","birthDate":"1990-01-01","gender":"FEMALE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"%s","lastName":"Doe","birthDate":"1990-01-01","gender":"FEMALE"}
                                """.formatted("a".repeat(101))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"1990-01-01","gender":"INVALID"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":null,"gender":"FEMALE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        LocalDate todayInManila = LocalDate.of(2027, 1, 11);
        LocalDate tomorrowInManila = todayInManila.plusDays(1);
        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"%s","gender":"FEMALE"}
                                """.formatted(tomorrowInManila)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"%s","gender":"FEMALE"}
                                """.formatted(todayInManila)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not valid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void anotherCustomersPassengerReturns404AndListOnlyShowsOwn() throws Exception {
        String aliceToken = loginCustomer("alice@test.example.com");
        String bobToken = loginCustomer("bob@test.example.com");

        String alicePassengerId = createPassenger(aliceToken, "Alice", "Smith", "1990-01-01", "FEMALE");
        String bobPassengerId = createPassenger(bobToken, "Bob", "Jones", "1985-05-05", "MALE");

        mockMvc.perform(get("/api/passengers/" + alicePassengerId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mockMvc.perform(put("/api/passengers/" + alicePassengerId)
                        .header("Authorization", "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Hacked","lastName":"Smith","birthDate":"1990-01-01","gender":"FEMALE"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/passengers/" + alicePassengerId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/passengers").header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(bobPassengerId));

        mockMvc.perform(get("/api/passengers/" + alicePassengerId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Alice"));
    }

    @Test
    void adminCanReadAllPassengersButCannotCreateEditOrDelete() throws Exception {
        String customerToken = loginCustomer("customer@test.example.com");
        String passengerId = createPassenger(customerToken, "Maria", "Ramos", "1995-03-03", "FEMALE");
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/passengers").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.hasItem(passengerId)));

        mockMvc.perform(get("/api/passengers/" + passengerId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Maria"));

        mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Admin","lastName":"Made","birthDate":"1990-01-01","gender":"OTHER"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));

        mockMvc.perform(put("/api/passengers/" + passengerId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Changed","lastName":"Ramos","birthDate":"1995-03-03","gender":"FEMALE"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/passengers/" + passengerId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/passengers/" + passengerId).header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Maria"));
    }

    @Test
    void listIsPagedAndSortedByLastNameThenFirstName() throws Exception {
        String token = loginCustomer("sorted@test.example.com");
        createPassenger(token, "Zoe", "Adams", "1990-01-01", "FEMALE");
        createPassenger(token, "Amy", "Adams", "1990-01-01", "FEMALE");
        createPassenger(token, "Bob", "Cruz", "1990-01-01", "MALE");

        mockMvc.perform(get("/api/passengers").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].firstName").value("Amy"))
                .andExpect(jsonPath("$.content[1].firstName").value("Zoe"))
                .andExpect(jsonPath("$.content[2].firstName").value("Bob"));

        mockMvc.perform(get("/api/passengers")
                        .param("page", "1")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].firstName").value("Bob"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void anonymousRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/passengers"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/passengers/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"1990-01-01","gender":"FEMALE"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/passengers/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Jane","lastName":"Doe","birthDate":"1990-01-01","gender":"FEMALE"}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/passengers/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    private String createPassenger(
            String token,
            String firstName,
            String lastName,
            String birthDate,
            String gender
    ) throws Exception {
        String body = mockMvc.perform(post("/api/passengers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"%s","lastName":"%s","birthDate":"%s","gender":"%s"}
                                """.formatted(firstName, lastName, birthDate, gender)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String loginCustomer(String email) throws Exception {
        register(email);
        return login(email, PASSWORD);
    }

    private String register(String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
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
