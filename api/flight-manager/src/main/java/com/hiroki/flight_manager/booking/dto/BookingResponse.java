package com.hiroki.flight_manager.booking.dto;

import com.hiroki.flight_manager.booking.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        String reference,
        BookingStatus status,
        BookingPassengerResponse passenger,
        List<BookingLegResponse> legs,
        List<BookingAddOnResponse> addOns,
        BigDecimal totalCost,
        Instant bookedAt,
        Instant cancelledAt,
        BigDecimal refundAmount
) {
}
