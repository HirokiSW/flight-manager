package com.hiroki.flight_manager.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BookingLegResponse(
        UUID id,
        Integer legOrder,
        UUID scheduleCabinClassId,
        UUID flightScheduleId,
        String flightNumber,
        UUID cabinClassId,
        String cabinClassName,
        UUID originCityId,
        UUID destinationCityId,
        Instant departureAt,
        Instant arrivalAt,
        BigDecimal segmentCost
) {
}
