package com.hiroki.flight_manager.city;

import com.hiroki.flight_manager.city.dto.CityResponse;
import com.hiroki.flight_manager.common.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CityService {

    private final CityRepository cityRepository;

    public CityService(CityRepository cityRepository) {
        this.cityRepository = cityRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<CityResponse> listCities(Pageable pageable) {
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), Sort.by("name"));
        return PageResponse.from(cityRepository.findAll(sorted).map(CityResponse::from));
    }
}
