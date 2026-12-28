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
    private static final Instant NOW = Instant.parse("2027-01-10T00:00:00Z");

    @Test
    void tokenCarriesUserIdRoleAndExpiry() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        JwtService service = new JwtService(SECRET, 120, clock);
        UUID userId = UUID.randomUUID();

        JwtService.IssuedToken issued = service.generate(userId, AccountRole.ADMIN);

        assertEquals(NOW.plusSeconds(120 * 60), issued.expiresAt());
        Claims claims = service.parse(issued.token());
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("ADMIN", claims.get("role", String.class));
        assertEquals(NOW.getEpochSecond(), claims.getIssuedAt().toInstant().getEpochSecond());
        assertEquals(NOW.plusSeconds(120 * 60).getEpochSecond(), claims.getExpiration().toInstant().getEpochSecond());
    }

    @Test
    void shortSecretStopsStartup() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        assertThrows(IllegalStateException.class, () -> new JwtService("a".repeat(31), 120, clock));
        assertThrows(IllegalStateException.class, () -> new JwtService("", 120, clock));
    }

    @Test
    void expiryIsValidatedAgainstInjectedClockNotSystemTime() {
        // A fixed instant in the past proves validation does not use system time.
        Instant past = Instant.parse("2020-01-01T00:00:00Z");
        JwtService issuer = new JwtService(SECRET, 120, Clock.fixed(past, ZoneOffset.UTC));
        UUID userId = UUID.randomUUID();
        JwtService.IssuedToken issued = issuer.generate(userId, AccountRole.CUSTOMER);

        JwtService beforeExpiry = new JwtService(
                SECRET, 120, Clock.fixed(past.plusSeconds(119 * 60), ZoneOffset.UTC));
        assertEquals(userId.toString(), beforeExpiry.parse(issued.token()).getSubject());

        JwtService afterExpiry = new JwtService(
                SECRET, 120, Clock.fixed(past.plusSeconds(121 * 60), ZoneOffset.UTC));
        assertThrows(JwtException.class, () -> afterExpiry.parse(issued.token()));
    }

    @Test
    void expiredTokenIsRejected() {
        Instant issuedAt = Instant.parse("2027-01-10T00:00:00Z");
        JwtService issuer = new JwtService(SECRET, 120, Clock.fixed(issuedAt, ZoneOffset.UTC));
        JwtService.IssuedToken issued = issuer.generate(UUID.randomUUID(), AccountRole.CUSTOMER);

        JwtService later = new JwtService(
                SECRET, 120, Clock.fixed(issuedAt.plusSeconds(3 * 60 * 60), ZoneOffset.UTC));
        assertThrows(JwtException.class, () -> later.parse(issued.token()));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = new JwtService(SECRET, 120, Clock.fixed(NOW, ZoneOffset.UTC));
        JwtService.IssuedToken issued = service.generate(UUID.randomUUID(), AccountRole.CUSTOMER);
        String tampered = issued.token() + "x";

        assertThrows(JwtException.class, () -> service.parse(tampered));
    }
}
