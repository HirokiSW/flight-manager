package com.hiroki.flight_manager.schedule;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlightScheduleRepository extends JpaRepository<FlightSchedule, UUID> {

    boolean existsByFlightIdAndDepartureAt(UUID flightId, Instant departureAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from FlightSchedule s where s.id = :id")
    Optional<FlightSchedule> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = """
            SELECT s FROM FlightSchedule s, Flight f
            WHERE s.flightId = f.id
              AND f.originCityId = :originCityId
              AND (:filterDestination = false OR f.destinationCityId = :destinationCityId)
              AND s.departureAt > :now
              AND (:filterDate = false OR (s.departureAt >= :from AND s.departureAt < :to))
            ORDER BY s.departureAt ASC, f.flightNumber ASC
            """, countQuery = """
            SELECT count(s) FROM FlightSchedule s, Flight f
            WHERE s.flightId = f.id
              AND f.originCityId = :originCityId
              AND (:filterDestination = false OR f.destinationCityId = :destinationCityId)
              AND s.departureAt > :now
              AND (:filterDate = false OR (s.departureAt >= :from AND s.departureAt < :to))
            """)
    Page<FlightSchedule> search(
            @Param("originCityId") UUID originCityId,
            @Param("filterDestination") boolean filterDestination,
            @Param("destinationCityId") UUID destinationCityId,
            @Param("now") Instant now,
            @Param("filterDate") boolean filterDate,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
