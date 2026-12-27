package com.hiroki.flight_manager.crew;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.crew.dto.CrewRequest;
import com.hiroki.flight_manager.crew.dto.CrewResponse;
import com.hiroki.flight_manager.security.AccessRules;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/crew")
public class CrewController {

    private final CrewService crewService;

    public CrewController(CrewService crewService) {
        this.crewService = crewService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AccessRules.ADMIN)
    public CrewResponse createCrew(@Valid @RequestBody CrewRequest request) {
        return crewService.createCrew(request);
    }

    @GetMapping
    @PreAuthorize(AccessRules.ADMIN)
    public PageResponse<CrewResponse> listCrew(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return crewService.listCrew(pageable);
    }

    @PutMapping("/{id}")
    @PreAuthorize(AccessRules.ADMIN)
    public CrewResponse updateCrew(
            @PathVariable UUID id,
            @Valid @RequestBody CrewRequest request
    ) {
        return crewService.updateCrew(id, request);
    }
}
