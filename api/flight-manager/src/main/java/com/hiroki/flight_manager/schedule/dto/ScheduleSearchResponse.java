package com.hiroki.flight_manager.schedule.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ScheduleSearchResponse(
        UUID id,
        UUID flightId,
        String flightNumber,
        UUID originCityId,
        UUID destinationCityId,
        Instant departureAt,
        Instant arrivalAt,
        long durationMinutes,
        List<SearchFareResponse> fares
) {
}
