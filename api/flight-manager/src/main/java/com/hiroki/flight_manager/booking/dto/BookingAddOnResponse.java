package com.hiroki.flight_manager.booking.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record BookingAddOnResponse(
        UUID id,
        UUID additionalItemId,
        String description,
        Integer quantity,
        BigDecimal unitPriceAtBooking,
        BigDecimal lineTotal
) {
}
