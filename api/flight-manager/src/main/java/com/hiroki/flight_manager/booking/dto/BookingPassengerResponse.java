package com.hiroki.flight_manager.booking.dto;

import com.hiroki.flight_manager.passenger.Gender;
import java.time.LocalDate;
import java.util.UUID;

public record BookingPassengerResponse(
        UUID id,
        String firstName,
        String lastName,
        String middleInitial,
        LocalDate birthDate,
        Gender gender
) {
}
