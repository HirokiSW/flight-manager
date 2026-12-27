package com.hiroki.flight_manager.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record BookingRequest(
        @NotNull UUID passengerId,
        @NotEmpty List<@NotNull UUID> legs,
        List<@Valid @NotNull BookingAddOnRequest> addOns
) {
    public BookingRequest {
        addOns = addOns == null ? List.of() : addOns;
    }
}
