package com.hiroki.flight_manager.booking;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingAdditionalItemRepository extends JpaRepository<BookingAdditionalItem, UUID> {

    List<BookingAdditionalItem> findByBookingIdIn(Collection<UUID> bookingIds);
}
