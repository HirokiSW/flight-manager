package com.hiroki.flight_manager.city.dto;

import com.hiroki.flight_manager.city.City;
import java.util.UUID;

public record CityResponse(
        UUID id,
        String name,
        String country,
        String timezone
) {
    public static CityResponse from(City city) {
        return new CityResponse(
                city.getId(),
                city.getName(),
                city.getCountry(),
                city.getTimezone());
    }
}
