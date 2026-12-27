package com.hiroki.flight_manager.crew.dto;

import com.hiroki.flight_manager.crew.CrewMember;
import java.util.UUID;

public record CrewResponse(
        UUID id,
        String firstName,
        String lastName
) {
    public static CrewResponse from(CrewMember crewMember) {
        return new CrewResponse(
                crewMember.getId(),
                crewMember.getFirstName(),
                crewMember.getLastName());
    }
}
