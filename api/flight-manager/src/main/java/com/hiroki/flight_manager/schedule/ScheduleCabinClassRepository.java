package com.hiroki.flight_manager.schedule;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScheduleCabinClassRepository extends JpaRepository<ScheduleCabinClass, UUID> {

    List<ScheduleCabinClass> findByFlightScheduleIdIn(Collection<UUID> flightScheduleIds);

    @Query(value = """
            SELECT count(*) FROM booking_segment bs
            JOIN schedule_cabin_class scc ON scc.id = bs.schedule_cabin_class_id
            WHERE scc.flight_schedule_id = :scheduleId
            """, nativeQuery = true)
    long countBookingSegmentsForSchedule(@Param("scheduleId") UUID scheduleId);
}
