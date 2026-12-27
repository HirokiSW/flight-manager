package com.hiroki.flight_manager.catalog.dto;

import com.hiroki.flight_manager.catalog.CabinClass;
import java.util.UUID;

public record CabinClassResponse(
        UUID id,
        String name
) {
    public static CabinClassResponse from(CabinClass cabinClass) {
        return new CabinClassResponse(cabinClass.getId(), cabinClass.getName());
    }
}
