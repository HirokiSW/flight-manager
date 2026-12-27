package com.hiroki.flight_manager.schedule.dto;

import com.hiroki.flight_manager.schedule.CrewRole;
import java.util.UUID;

public record CrewAssignmentResponse(
        UUID id,
        UUID crewMemberId,
        String firstName,
        String lastName,
        CrewRole role
) {
}
