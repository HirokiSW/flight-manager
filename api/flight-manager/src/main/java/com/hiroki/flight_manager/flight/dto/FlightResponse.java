package com.hiroki.flight_manager.flight.dto;

import com.hiroki.flight_manager.flight.Flight;
import java.util.UUID;

public record FlightResponse(
        UUID id,
        String flightNumber,
        UUID originCityId,
        UUID destinationCityId
) {
    public static FlightResponse from(Flight flight) {
        return new FlightResponse(
                flight.getId(),
                flight.getFlightNumber(),
                flight.getOriginCityId(),
                flight.getDestinationCityId());
    }
}
