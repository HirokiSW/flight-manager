package com.hiroki.flight_manager.report.dto;

import com.hiroki.flight_manager.schedule.CrewRole;
import java.time.Instant;
import java.util.UUID;

public record CrewAssignmentReportRow(
        UUID scheduleId,
        UUID flightId,
        String flightNumber,
        UUID originCityId,
        UUID destinationCityId,
        Instant departureAt,
        Instant arrivalAt,
        UUID crewMemberId,
        String firstName,
        String lastName,
        CrewRole role
) {
}
