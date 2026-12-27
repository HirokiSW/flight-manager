package com.hiroki.flight_manager.schedule.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScheduleRequest(
        @NotNull UUID flightId,
        @NotNull Instant departureAt,
        @NotNull Instant arrivalAt,
        @NotEmpty @Valid List<@NotNull FareRequest> fares,
        @NotEmpty @Valid List<@NotNull AssignmentRequest> crew
) {
}
