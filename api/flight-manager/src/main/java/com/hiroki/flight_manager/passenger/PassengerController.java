package com.hiroki.flight_manager.passenger;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.passenger.dto.PassengerRequest;
import com.hiroki.flight_manager.passenger.dto.PassengerResponse;
import com.hiroki.flight_manager.security.AccessRules;
import com.hiroki.flight_manager.security.CurrentUser;
import com.hiroki.flight_manager.security.dto.AppUserPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/passengers")
public class PassengerController {

    private final PassengerService passengerService;
    private final CurrentUser currentUser;

    public PassengerController(PassengerService passengerService, CurrentUser currentUser) {
        this.passengerService = passengerService;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AccessRules.CUSTOMER)
    public PassengerResponse createPassenger(@Valid @RequestBody PassengerRequest request) {
        return passengerService.createPassenger(request, currentUser.require());
    }

    @GetMapping
    public PageResponse<PassengerResponse> listPassengers(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return passengerService.listPassengers(pageable, currentUser.require());
    }

    @GetMapping("/{id}")
    public PassengerResponse getPassenger(@PathVariable UUID id) {
        return passengerService.getPassenger(id, currentUser.require());
    }

    @PutMapping("/{id}")
    @PreAuthorize(AccessRules.CUSTOMER)
    public PassengerResponse updatePassenger(
            @PathVariable UUID id,
            @Valid @RequestBody PassengerRequest request
    ) {
        return passengerService.updatePassenger(id, request, currentUser.require());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(AccessRules.CUSTOMER)
    public void deletePassenger(@PathVariable UUID id) {
        passengerService.deletePassenger(id, currentUser.require());
    }
}
