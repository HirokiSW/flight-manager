package com.hiroki.flight_manager.passenger.dto;

import com.hiroki.flight_manager.passenger.Gender;
import com.hiroki.flight_manager.passenger.Passenger;
import java.time.LocalDate;
import java.util.UUID;

public record PassengerResponse(
        UUID id,
        UUID userId,
        String firstName,
        String lastName,
        String middleInitial,
        LocalDate birthDate,
        Gender gender
) {
    public static PassengerResponse from(Passenger passenger) {
        return new PassengerResponse(
                passenger.getId(),
                passenger.getUserId(),
                passenger.getFirstName(),
                passenger.getLastName(),
                passenger.getMiddleInitial(),
                passenger.getBirthDate(),
                passenger.getGender());
    }
}
