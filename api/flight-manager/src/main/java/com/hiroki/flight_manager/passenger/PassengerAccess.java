package com.hiroki.flight_manager.passenger;

import com.hiroki.flight_manager.common.exception.NotFoundException;
import com.hiroki.flight_manager.security.dto.AppUserPrincipal;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PassengerAccess {

    private final PassengerRepository passengerRepository;

    public PassengerAccess(PassengerRepository passengerRepository) {
        this.passengerRepository = passengerRepository;
    }

    public Passenger findForRead(UUID id, AppUserPrincipal me) {
        Passenger passenger = find(id);
        if (!me.isAdmin() && !passenger.getUserId().equals(me.id())) {
            throw notFound(id);
        }
        return passenger;
    }

    public Passenger findForWrite(UUID id, AppUserPrincipal me) {
        Passenger passenger = find(id);
        if (!passenger.getUserId().equals(me.id())) {
            throw notFound(id);
        }
        return passenger;
    }

    private Passenger find(UUID id) {
        return passengerRepository.findById(id)
                .orElseThrow(() -> notFound(id));
    }

    private NotFoundException notFound(UUID id) {
        return new NotFoundException("Passenger not found: " + id);
    }
}
