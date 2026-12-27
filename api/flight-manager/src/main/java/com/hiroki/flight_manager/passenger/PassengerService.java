package com.hiroki.flight_manager.passenger;

import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.common.exception.BadRequestException;
import com.hiroki.flight_manager.passenger.dto.PassengerRequest;
import com.hiroki.flight_manager.passenger.dto.PassengerResponse;
import com.hiroki.flight_manager.security.dto.AppUserPrincipal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PassengerService {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final Sort LIST_SORT = Sort.by("lastName", "firstName");

    private final PassengerRepository passengerRepository;
    private final PassengerAccess passengerAccess;
    private final Clock clock;

    public PassengerService(
            PassengerRepository passengerRepository,
            PassengerAccess passengerAccess,
            Clock clock
    ) {
        this.passengerRepository = passengerRepository;
        this.passengerAccess = passengerAccess;
        this.clock = clock;
    }

    @Transactional
    public PassengerResponse createPassenger(PassengerRequest request, AppUserPrincipal me) {
        validateBirthDate(request.birthDate());
        Passenger passenger = new Passenger(
                UUID.randomUUID(),
                me.id(),
                request.firstName(),
                request.lastName(),
                request.middleInitial(),
                request.birthDate(),
                request.gender());
        return PassengerResponse.from(passengerRepository.save(passenger));
    }

    @Transactional(readOnly = true)
    public PageResponse<PassengerResponse> listPassengers(Pageable pageable, AppUserPrincipal me) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), LIST_SORT);
        Page<Passenger> page = me.isAdmin()
                ? passengerRepository.findAll(sorted)
                : passengerRepository.findByUserId(me.id(), sorted);
        return PageResponse.from(page.map(PassengerResponse::from));
    }

    @Transactional(readOnly = true)
    public PassengerResponse getPassenger(UUID id, AppUserPrincipal me) {
        return PassengerResponse.from(passengerAccess.findForRead(id, me));
    }

    @Transactional
    public PassengerResponse updatePassenger(UUID id, PassengerRequest request, AppUserPrincipal me) {
        validateBirthDate(request.birthDate());
        Passenger passenger = passengerAccess.findForWrite(id, me);
        passenger.update(
                request.firstName(),
                request.lastName(),
                request.middleInitial(),
                request.birthDate(),
                request.gender());
        return PassengerResponse.from(passenger);
    }

    @Transactional
    public void deletePassenger(UUID id, AppUserPrincipal me) {
        Passenger passenger = passengerAccess.findForWrite(id, me);
        passengerRepository.delete(passenger);
        passengerRepository.flush();
    }

    private void validateBirthDate(LocalDate birthDate) {
        LocalDate today = LocalDate.now(clock.withZone(MANILA));
        if (birthDate.isAfter(today)) {
            throw new BadRequestException("Birth date cannot be in the future");
        }
    }
}
