package com.hiroki.flight_manager.schedule.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record FareResponse(
        UUID id,
        UUID cabinClassId,
        String cabinClassName,
        BigDecimal farePrice,
        Integer seatCapacity
) {
}
