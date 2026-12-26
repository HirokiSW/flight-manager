package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hiroki.flight_manager.common.web.RequestLoggingFilter;
import com.hiroki.flight_manager.config.AdminBootstrap;
import com.hiroki.testsupport.AdminOnlyTestController;
import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Import({TestcontainersConfiguration.class, AdminOnlyTestController.class})
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AuthorizationApiTests {

    private static final String JWT_SECRET = "test-secret-that-is-at-least-32-bytes-long";
    private static final String ADMIN_EMAIL = "admin@test.example.com";
    private static final String ADMIN_PASSWORD = "admin-password";
    private static final String PASSWORD = "password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdminBootstrap adminBootstrap;

    @BeforeEach
    void ensureAdmin() {
        adminBootstrap.run(null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM app_user WHERE email LIKE '%@test.example.com' AND email <> ?", ADMIN_EMAIL);
    }

    @Test
    void meReturnsCurrentUserAndRequiresToken() throws Exception {
        String email = "me@test.example.com";
        String userId = JsonPath.read(register(email, PASSWORD), "$.id");
        String token = login(email, PASSWORD);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(userId))
            .andExpect(jsonPath("$.email").value(email))
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andExpect(jsonPath("$.password").doesNotExist());

        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
            .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-valid-token"))
            .andExpect(status().isUnauthorized());

        String expired = expiredToken(UUID.randomUUID());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expired))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void wrongRoleReturns403() throws Exception {
        String email = "customer@test.example.com";
        register(email, PASSWORD);
        String customerToken = login(email, PASSWORD);
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/test/admin-only"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/test/admin-only").header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.error").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/test/admin-only").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value("true"));
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() throws Exception {
        mockMvc.perform(get("/actuator/health")
                .header("Origin", "http://localhost:5173"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/auth/login")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Content-Type"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/auth/login")
                .header("Origin", "http://evil.example.com")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/health")
                .header("Origin", "http://evil.example.com"))
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void healthIsPublicWithoutDetailsAndOtherActuatorPathsAreHidden() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andReturn();
        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("components"), body);
        assertFalse(body.contains("details"), body);
        assertFalse(body.contains("db"), body);

        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        mockMvc.perform(get("/actuator/env").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/beans").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound());
    }

    @Test
    void swaggerIsPublicAndDefinesBearerAuth() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
            .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
            .andExpect(jsonPath("$.security[0].bearerAuth").exists());

        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());
    }

    @Test
    void requestLoggingAddsRequestIdHeaderAndSafeLogLine(CapturedOutput output) throws Exception {
        String email = "log@test.example.com";
        register(email, PASSWORD);
        String token = login(email, PASSWORD);

        MvcResult first = mockMvc.perform(get("/api/auth/me")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
        String firstId = first.getResponse().getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
        assertNotNull(firstId);
        UUID.fromString(firstId);

        MvcResult second = mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andReturn();
        String secondId = second.getResponse().getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);
        assertNotNull(secondId);
        assertNotEquals(firstId, secondId);

        assertTrue(output.getOut().contains("requestId") || output.getOut().contains("[" + firstId + "]"),
            "log output should include request ID pattern");
        String logLine = output.getOut().lines()
            .filter(line -> line.contains("method=GET path=/api/auth/me status=200 durationMs="))
            .findFirst()
            .orElseThrow(() -> new AssertionError("Request log line not found in output"));
        assertTrue(logLine.contains("[" + firstId + "]"), logLine);
        assertFalse(logLine.contains(token), logLine);
        assertFalse(logLine.contains(PASSWORD), logLine);
    }

    private String expiredToken(UUID userId) {
        Instant past = Instant.now().minusSeconds(3600);
        return Jwts.builder()
            .subject(userId.toString())
            .claim("role", "CUSTOMER")
            .issuedAt(Date.from(past))
            .expiration(Date.from(past.plusSeconds(60)))
            .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
            .compact();
    }

    private String register(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password)))
            .andExpect(status().isOk())
            .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

}
