package com.hiroki.flight_manager.catalog;

import com.hiroki.flight_manager.catalog.dto.AdditionalItemResponse;
import com.hiroki.flight_manager.catalog.dto.CabinClassResponse;
import com.hiroki.flight_manager.common.dto.PageResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/cabin-classes")
    public PageResponse<CabinClassResponse> listCabinClasses(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return catalogService.listCabinClasses(pageable);
    }

    @GetMapping("/additional-items")
    public PageResponse<AdditionalItemResponse> listAdditionalItems(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return catalogService.listAdditionalItems(pageable);
    }
}
