package com.hiroki.flight_manager.passenger.dto;

import com.hiroki.flight_manager.passenger.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PassengerRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 10) String middleInitial,
        @NotNull LocalDate birthDate,
        @NotNull Gender gender
) {
    public PassengerRequest {
        if (firstName != null) {
            firstName = firstName.trim();
        }
        if (lastName != null) {
            lastName = lastName.trim();
        }
        if (middleInitial != null) {
            middleInitial = middleInitial.trim();
            if (middleInitial.isEmpty()) {
                middleInitial = null;
            }
        }
    }
}
