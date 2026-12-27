package com.hiroki.flight_manager.catalog.dto;

import com.hiroki.flight_manager.catalog.AdditionalItem;
import java.math.BigDecimal;
import java.util.UUID;

public record AdditionalItemResponse(
        UUID id,
        String description,
        BigDecimal unitPrice
) {
    public static AdditionalItemResponse from(AdditionalItem item) {
        return new AdditionalItemResponse(item.getId(), item.getDescription(), item.getUnitPrice());
    }
}
