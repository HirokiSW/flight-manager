package com.hiroki.flight_manager.schedule;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlightScheduleRepository extends JpaRepository<FlightSchedule, UUID> {

    boolean existsByFlightIdAndDepartureAt(UUID flightId, Instant departureAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from FlightSchedule s where s.id = :id")
    Optional<FlightSchedule> findByIdForUpdate(@Param("id") UUID id);
}
