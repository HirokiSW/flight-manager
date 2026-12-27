package com.hiroki.flight_manager.flight;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.flight.dto.FlightResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightService {

    private final FlightRepository flightRepository;

    public FlightService(FlightRepository flightRepository) {
        this.flightRepository = flightRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<FlightResponse> listFlights(Pageable pageable) {
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), Sort.by("flightNumber"));
        return PageResponse.from(flightRepository.findAll(sorted).map(FlightResponse::from));
    }
}
