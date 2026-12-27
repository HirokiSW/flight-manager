package com.hiroki.flight_manager.booking;

import com.hiroki.flight_manager.common.exception.NotFoundException;
import com.hiroki.flight_manager.passenger.Passenger;
import com.hiroki.flight_manager.passenger.PassengerRepository;
import com.hiroki.flight_manager.security.dto.AppUserPrincipal;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class BookingAccess {

    private final BookingRepository bookingRepository;
    private final PassengerRepository passengerRepository;

    public BookingAccess(BookingRepository bookingRepository, PassengerRepository passengerRepository) {
        this.bookingRepository = bookingRepository;
        this.passengerRepository = passengerRepository;
    }

    public Booking findForRead(UUID id, AppUserPrincipal me) {
        Booking booking = bookingRepository.findById(id).orElseThrow(() -> notFound(id));
        if (me.isAdmin()) {
            return booking;
        }
        Passenger passenger = passengerRepository.findById(booking.getPassengerId())
                .orElseThrow(() -> notFound(id));
        if (!passenger.getUserId().equals(me.id())) {
            throw notFound(id);
        }
        return booking;
    }

    private NotFoundException notFound(UUID id) {
        return new NotFoundException("Booking not found: " + id);
    }
}
