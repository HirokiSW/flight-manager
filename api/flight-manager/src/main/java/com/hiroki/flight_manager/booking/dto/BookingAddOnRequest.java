package com.hiroki.flight_manager.booking.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record BookingAddOnRequest(
        @NotNull UUID itemId,
        @NotNull @Min(1) @Max(10) Integer quantity
) {
}
