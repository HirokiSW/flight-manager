package com.hiroki.flight_manager.booking;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingSegmentRepository extends JpaRepository<BookingSegment, UUID> {

    List<BookingSegment> findByBookingIdInOrderByLegOrderAsc(Collection<UUID> bookingIds);
}
