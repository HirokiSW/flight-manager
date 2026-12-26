package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.hiroki.flight_manager.security.JwtService;
import com.hiroki.flight_manager.user.AccountRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTests {

    private static final String SECRET = "unit-test-secret-that-is-at-least-32-bytes";

    @Test
    void tokenCarriesUserIdRoleAndExpiry() {
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        JwtService service = new JwtService(SECRET, 120, clock);
        UUID userId = UUID.randomUUID();

        JwtService.IssuedToken issued = service.generate(userId, AccountRole.ADMIN);

        assertEquals(now.plusSeconds(120 * 60), issued.expiresAt());
        Claims claims = service.parse(issued.token());
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("ADMIN", claims.get("role", String.class));
        assertEquals(now.getEpochSecond(), claims.getIssuedAt().toInstant().getEpochSecond());
        assertEquals(now.plusSeconds(120 * 60).getEpochSecond(), claims.getExpiration().toInstant().getEpochSecond());
    }

    @Test
    void shortSecretStopsStartup() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalStateException.class, () -> new JwtService("a".repeat(31), 120, clock));
        assertThrows(IllegalStateException.class, () -> new JwtService("", 120, clock));
    }

    @Test
    void expiredTokenIsRejected() {
        Instant past = Instant.now().minusSeconds(3 * 60 * 60);
        Clock pastClock = Clock.fixed(past, ZoneOffset.UTC);
        JwtService service = new JwtService(SECRET, 120, pastClock);
        JwtService.IssuedToken issued = service.generate(UUID.randomUUID(), AccountRole.CUSTOMER);

        assertThrows(JwtException.class, () -> service.parse(issued.token()));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = new JwtService(SECRET, 120, Clock.systemUTC());
        JwtService.IssuedToken issued = service.generate(UUID.randomUUID(), AccountRole.CUSTOMER);
        String tampered = issued.token() + "x";

        assertThrows(JwtException.class, () -> service.parse(tampered));
    }
}
