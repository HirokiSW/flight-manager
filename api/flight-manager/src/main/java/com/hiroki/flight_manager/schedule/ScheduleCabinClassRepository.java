package com.hiroki.flight_manager.schedule;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScheduleCabinClassRepository extends JpaRepository<ScheduleCabinClass, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from ScheduleCabinClass f where f.id = :id")
    Optional<ScheduleCabinClass> findByIdForUpdate(@Param("id") UUID id);

    List<ScheduleCabinClass> findByFlightScheduleIdIn(Collection<UUID> flightScheduleIds);

    @Query(value = """
            SELECT count(*) FROM booking_segment bs
            JOIN schedule_cabin_class scc ON scc.id = bs.schedule_cabin_class_id
            WHERE scc.flight_schedule_id = :scheduleId
            """, nativeQuery = true)
    long countBookingSegmentsForSchedule(@Param("scheduleId") UUID scheduleId);

    @Query(value = """
            SELECT bs.schedule_cabin_class_id, count(*)
            FROM booking_segment bs
            JOIN booking b ON b.id = bs.booking_id
            WHERE b.status = 'CONFIRMED'
              AND bs.schedule_cabin_class_id IN (:fareIds)
            GROUP BY bs.schedule_cabin_class_id
            """, nativeQuery = true)
    List<Object[]> countConfirmedBookingsByScheduleCabinClassIds(
            @Param("fareIds") Collection<UUID> fareIds);
}
