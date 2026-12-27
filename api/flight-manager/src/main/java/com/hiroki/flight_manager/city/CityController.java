package com.hiroki.flight_manager.city;

import com.hiroki.flight_manager.city.dto.CityResponse;
import com.hiroki.flight_manager.common.dto.PageResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cities")
public class CityController {

    private final CityService cityService;

    public CityController(CityService cityService) {
        this.cityService = cityService;
    }

    @GetMapping
    public PageResponse<CityResponse> listCities(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return cityService.listCities(pageable);
    }
}
