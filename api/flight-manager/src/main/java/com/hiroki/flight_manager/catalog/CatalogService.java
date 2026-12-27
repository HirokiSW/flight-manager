package com.hiroki.flight_manager.catalog;

import com.hiroki.flight_manager.catalog.dto.AdditionalItemResponse;
import com.hiroki.flight_manager.catalog.dto.CabinClassResponse;
import com.hiroki.flight_manager.common.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final CabinClassRepository cabinClassRepository;
    private final AdditionalItemRepository additionalItemRepository;

    public CatalogService(
            CabinClassRepository cabinClassRepository,
            AdditionalItemRepository additionalItemRepository
    ) {
        this.cabinClassRepository = cabinClassRepository;
        this.additionalItemRepository = additionalItemRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<CabinClassResponse> listCabinClasses(Pageable pageable) {
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), Sort.by("name"));
        return PageResponse.from(cabinClassRepository.findAll(sorted).map(CabinClassResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdditionalItemResponse> listAdditionalItems(Pageable pageable) {
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), Sort.by("description"));
        return PageResponse.from(
                additionalItemRepository.findByActiveTrue(sorted).map(AdditionalItemResponse::from));
    }
}
