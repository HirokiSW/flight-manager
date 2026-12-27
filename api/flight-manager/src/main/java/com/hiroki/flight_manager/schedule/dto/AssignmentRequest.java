package com.hiroki.flight_manager.schedule.dto;

import com.hiroki.flight_manager.schedule.CrewRole;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AssignmentRequest(
        @NotNull UUID crewMemberId,
        @NotNull CrewRole role
) {
}
