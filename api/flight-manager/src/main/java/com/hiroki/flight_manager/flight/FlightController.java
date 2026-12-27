package com.hiroki.flight_manager.flight;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.flight.dto.FlightResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/flights")
public class FlightController {

    private final FlightService flightService;

    public FlightController(FlightService flightService) {
        this.flightService = flightService;
    }

    @GetMapping
    public PageResponse<FlightResponse> listFlights(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return flightService.listFlights(pageable);
    }
}
