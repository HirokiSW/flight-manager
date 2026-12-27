package com.hiroki.flight_manager.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BookingReferenceGeneratorTests {

    @Test
    void usesYearFromBookedAtInManila() {
        BookingReferenceGenerator generator = new BookingReferenceGenerator(ref -> false, () -> "ABCDE");

        assertEquals("FM-2027-ABCDE", generator.generate(Instant.parse("2026-12-31T16:00:00Z")));
        assertEquals("FM-2026-ABCDE", generator.generate(Instant.parse("2026-12-31T15:59:59Z")));
    }

    @Test
    void retriesWhenCandidateAlreadyExists() {
        Deque<String> candidates = new ArrayDeque<>(List.of("AAAAA", "BBBBB", "CCCCC"));
        BookingReferenceGenerator generator = new BookingReferenceGenerator(
                ref -> !ref.endsWith("CCCCC"),
                candidates::removeFirst);

        assertEquals("FM-2026-CCCCC", generator.generate(Instant.parse("2026-06-01T00:00:00Z")));
        assertTrue(candidates.isEmpty());
    }

    @Test
    void failsAfterRepeatedCollisions() {
        BookingReferenceGenerator generator = new BookingReferenceGenerator(ref -> true, () -> "AAAAA");

        assertThrows(
                IllegalStateException.class,
                () -> generator.generate(Instant.parse("2026-06-01T00:00:00Z")));
    }

    @Test
    void randomCodesUseAllowedAlphabet() {
        BookingReferenceGenerator generator = new BookingReferenceGenerator(ref -> false, null);
        Set<Character> allowed = new HashSet<>();
        for (char c : BookingReferenceGenerator.ALPHABET.toCharArray()) {
            allowed.add(c);
        }

        for (int i = 0; i < 100; i++) {
            String reference = generator.generate(Instant.parse("2026-06-01T00:00:00Z"));
            assertTrue(reference.matches("FM-2026-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{5}"));
            for (char c : reference.substring(8).toCharArray()) {
                assertTrue(allowed.contains(c));
            }
        }
    }
}
