package com.hiroki.flight_manager.booking;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class BookingReferenceGenerator {

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 5;
    private static final int MAX_ATTEMPTS = 20;
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    private final Predicate<String> exists;
    private final Supplier<String> candidateSupplier;
    private final SecureRandom random;

    @Autowired
    public BookingReferenceGenerator(BookingRepository bookingRepository) {
        this(bookingRepository::existsByBookingReference, null);
    }

    BookingReferenceGenerator(Predicate<String> exists, Supplier<String> candidateSupplier) {
        this.exists = exists;
        this.candidateSupplier = candidateSupplier;
        this.random = new SecureRandom();
    }

    public String generate(Instant bookedAt) {
        int year = LocalDate.ofInstant(bookedAt, MANILA).getYear();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = candidateSupplier == null ? randomCode() : candidateSupplier.get();
            String reference = "FM-" + year + "-" + code;
            if (!exists.test(reference)) {
                return reference;
            }
        }
        throw new IllegalStateException("Could not generate a unique booking reference");
    }

    private String randomCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
