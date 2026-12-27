package com.hiroki.flight_manager.schedule.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record FareRequest(
        @NotNull UUID cabinClassId,
        @NotNull
        @DecimalMin("0.00")
        @DecimalMax("99999999.99")
        @Digits(integer = 8, fraction = 2)
        BigDecimal farePrice,
        @NotNull
        @Min(1)
        @Max(2147483647)
        Integer seatCapacity
) {
}
