package com.hiroki.flight_manager.schedule;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrewAssignmentRepository extends JpaRepository<CrewAssignment, UUID> {

    List<CrewAssignment> findByFlightScheduleIdIn(Collection<UUID> flightScheduleIds);

    Optional<CrewAssignment> findByFlightScheduleIdAndCrewMemberId(UUID flightScheduleId, UUID crewMemberId);

    boolean existsByFlightScheduleIdAndCrewMemberId(UUID flightScheduleId, UUID crewMemberId);

    long countByFlightScheduleId(UUID flightScheduleId);

    @Query("""
            select count(a) from CrewAssignment a, FlightSchedule s
            where a.flightScheduleId = s.id
              and a.crewMemberId = :crewMemberId
              and s.id <> :excludeScheduleId
              and s.departureAt < :arrivalAt
              and s.arrivalAt > :departureAt
            """)
    long countOverlappingAssignments(
            @Param("crewMemberId") UUID crewMemberId,
            @Param("excludeScheduleId") UUID excludeScheduleId,
            @Param("departureAt") Instant departureAt,
            @Param("arrivalAt") Instant arrivalAt);
}
