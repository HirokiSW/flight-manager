package com.hiroki.flight_manager.schedule;

import com.hiroki.flight_manager.catalog.CabinClass;
import com.hiroki.flight_manager.catalog.CabinClassRepository;
import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.common.exception.BadRequestException;
import com.hiroki.flight_manager.common.exception.ConflictException;
import com.hiroki.flight_manager.common.exception.NotFoundException;
import com.hiroki.flight_manager.crew.CrewMember;
import com.hiroki.flight_manager.crew.CrewMemberRepository;
import com.hiroki.flight_manager.flight.Flight;
import com.hiroki.flight_manager.flight.FlightRepository;
import com.hiroki.flight_manager.schedule.dto.AssignmentRequest;
import com.hiroki.flight_manager.schedule.dto.CrewAssignmentResponse;
import com.hiroki.flight_manager.schedule.dto.FareRequest;
import com.hiroki.flight_manager.schedule.dto.FareResponse;
import com.hiroki.flight_manager.schedule.dto.ScheduleRequest;
import com.hiroki.flight_manager.schedule.dto.ScheduleResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleService {

    private static final Sort LIST_SORT = Sort.by("departureAt", "id");

    private final FlightRepository flightRepository;
    private final CabinClassRepository cabinClassRepository;
    private final CrewMemberRepository crewMemberRepository;
    private final FlightScheduleRepository flightScheduleRepository;
    private final ScheduleCabinClassRepository scheduleCabinClassRepository;
    private final CrewAssignmentRepository crewAssignmentRepository;
    private final Clock clock;

    public ScheduleService(
            FlightRepository flightRepository,
            CabinClassRepository cabinClassRepository,
            CrewMemberRepository crewMemberRepository,
            FlightScheduleRepository flightScheduleRepository,
            ScheduleCabinClassRepository scheduleCabinClassRepository,
            CrewAssignmentRepository crewAssignmentRepository,
            Clock clock
    ) {
        this.flightRepository = flightRepository;
        this.cabinClassRepository = cabinClassRepository;
        this.crewMemberRepository = crewMemberRepository;
        this.flightScheduleRepository = flightScheduleRepository;
        this.scheduleCabinClassRepository = scheduleCabinClassRepository;
        this.crewAssignmentRepository = crewAssignmentRepository;
        this.clock = clock;
    }

    @Transactional
    public ScheduleResponse createSchedule(ScheduleRequest request) {
        Instant now = clock.instant();
        if (!request.departureAt().isAfter(now)) {
            throw new BadRequestException("Departure time must be in the future");
        }
        if (!request.arrivalAt().isAfter(request.departureAt())) {
            throw new BadRequestException("Arrival time must be after departure time");
        }

        Flight flight = flightRepository.findByIdForUpdate(request.flightId())
                .orElseThrow(() -> new BadRequestException("Flight not found"));

        Set<UUID> cabinClassIds = new LinkedHashSet<>();
        for (FareRequest fare : request.fares()) {
            if (!cabinClassIds.add(fare.cabinClassId())) {
                throw new BadRequestException("Duplicate cabin class in fares");
            }
        }
        Map<UUID, CabinClass> cabinClasses = cabinClassRepository.findAllById(cabinClassIds).stream()
                .collect(Collectors.toMap(CabinClass::getId, Function.identity()));
        if (cabinClasses.size() != cabinClassIds.size()) {
            throw new BadRequestException("Cabin class not found");
        }

        Set<UUID> crewMemberIds = new LinkedHashSet<>();
        for (AssignmentRequest assignment : request.crew()) {
            if (!crewMemberIds.add(assignment.crewMemberId())) {
                throw new BadRequestException("Duplicate crew member in crew assignments");
            }
        }

        UUID scheduleId = UUID.randomUUID();
        List<UUID> sortedCrewMemberIds = crewMemberIds.stream().sorted().toList();
        Map<UUID, CrewMember> crewMembers = new HashMap<>();
        for (UUID crewMemberId : sortedCrewMemberIds) {
            CrewMember crewMember = crewMemberRepository.findByIdForUpdate(crewMemberId)
                    .orElseThrow(() -> new BadRequestException("Crew member not found"));
            crewMembers.put(crewMemberId, crewMember);
        }

        if (flightScheduleRepository.existsByFlightIdAndDepartureAt(
                request.flightId(), request.departureAt())) {
            throw new ConflictException(
                    "SCHEDULE_CONFLICT",
                    "A schedule for this flight already exists at that departure time");
        }

        FlightSchedule schedule = flightScheduleRepository.save(new FlightSchedule(
                scheduleId, flight.getId(), request.departureAt(), request.arrivalAt()));

        List<ScheduleCabinClass> fares = request.fares().stream()
                .map(fare -> new ScheduleCabinClass(
                        UUID.randomUUID(),
                        scheduleId,
                        fare.cabinClassId(),
                        fare.farePrice(),
                        fare.seatCapacity()))
                .toList();
        scheduleCabinClassRepository.saveAll(fares);

        for (UUID crewMemberId : sortedCrewMemberIds) {
            if (crewAssignmentRepository.countOverlappingAssignments(
                    crewMemberId, scheduleId, request.departureAt(), request.arrivalAt()) > 0) {
                throw new ConflictException(
                        "CREW_SCHEDULE_OVERLAP",
                        "Crew member is already assigned to an overlapping schedule");
            }
        }

        List<CrewAssignment> assignments = request.crew().stream()
                .map(assignment -> new CrewAssignment(
                        UUID.randomUUID(),
                        scheduleId,
                        assignment.crewMemberId(),
                        assignment.role()))
                .toList();
        crewAssignmentRepository.saveAll(assignments);

        return buildResponse(schedule, flight, fares, assignments, cabinClasses, crewMembers);
    }

    @Transactional(readOnly = true)
    public PageResponse<ScheduleResponse> listSchedules(Pageable pageable) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), LIST_SORT);
        Page<FlightSchedule> page = flightScheduleRepository.findAll(sorted);
        List<ScheduleResponse> content = toResponses(page.getContent());
        return new PageResponse<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ScheduleResponse getSchedule(UUID id) {
        FlightSchedule schedule = flightScheduleRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Schedule not found"));
        return toResponses(List.of(schedule)).get(0);
    }

    @Transactional
    public ScheduleResponse addAssignment(UUID scheduleId, AssignmentRequest request) {
        FlightSchedule schedule = flightScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new NotFoundException("Schedule not found"));
        crewMemberRepository.findByIdForUpdate(request.crewMemberId())
                .orElseThrow(() -> new BadRequestException("Crew member not found"));
        if (crewAssignmentRepository.existsByFlightScheduleIdAndCrewMemberId(
                scheduleId, request.crewMemberId())) {
            throw new ConflictException(
                    "CREW_ALREADY_ASSIGNED",
                    "Crew member is already assigned to this schedule");
        }
        if (crewAssignmentRepository.countOverlappingAssignments(
                request.crewMemberId(),
                scheduleId,
                schedule.getDepartureAt(),
                schedule.getArrivalAt()) > 0) {
            throw new ConflictException(
                    "CREW_SCHEDULE_OVERLAP",
                    "Crew member is already assigned to an overlapping schedule");
        }
        crewAssignmentRepository.saveAndFlush(new CrewAssignment(
                UUID.randomUUID(),
                scheduleId,
                request.crewMemberId(),
                request.role()));
        return toResponses(List.of(schedule)).get(0);
    }

    @Transactional
    public void removeAssignment(UUID scheduleId, UUID crewMemberId) {
        flightScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new NotFoundException("Schedule not found"));
        CrewAssignment assignment = crewAssignmentRepository
                .findByFlightScheduleIdAndCrewMemberId(scheduleId, crewMemberId)
                .orElseThrow(() -> new NotFoundException("Crew assignment not found"));
        if (crewAssignmentRepository.countByFlightScheduleId(scheduleId) <= 1) {
            throw new ConflictException(
                    "LAST_CREW_MEMBER",
                    "Cannot remove the last crew assignment from a schedule");
        }
        crewAssignmentRepository.delete(assignment);
        crewAssignmentRepository.flush();
    }

    @Transactional
    public void deleteSchedule(UUID id) {
        FlightSchedule schedule = flightScheduleRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Schedule not found"));
        List<UUID> fareIds = scheduleCabinClassRepository.findByFlightScheduleIdIn(List.of(id)).stream()
                .map(ScheduleCabinClass::getId)
                .sorted()
                .toList();
        for (UUID fareId : fareIds) {
            scheduleCabinClassRepository.findByIdForUpdate(fareId);
        }
        if (scheduleCabinClassRepository.countBookingSegmentsForSchedule(id) > 0) {
            throw new ConflictException("SCHEDULE_IN_USE", "Schedule has bookings and cannot be deleted");
        }
        flightScheduleRepository.delete(schedule);
        flightScheduleRepository.flush();
    }

    private ScheduleResponse buildResponse(
            FlightSchedule schedule,
            Flight flight,
            List<ScheduleCabinClass> fares,
            List<CrewAssignment> assignments,
            Map<UUID, CabinClass> cabinClasses,
            Map<UUID, CrewMember> crewMembers
    ) {
        List<FareResponse> fareResponses = fares.stream()
                .map(fare -> {
                    CabinClass cabinClass = cabinClasses.get(fare.getCabinClassId());
                    return new FareResponse(
                            fare.getId(),
                            fare.getCabinClassId(),
                            cabinClass.getName(),
                            fare.getFarePrice(),
                            fare.getSeatCapacity());
                })
                .sorted(Comparator.comparing(FareResponse::cabinClassName)
                        .thenComparing(FareResponse::cabinClassId))
                .toList();
        List<CrewAssignmentResponse> crewResponses = assignments.stream()
                .map(assignment -> {
                    CrewMember member = crewMembers.get(assignment.getCrewMemberId());
                    return new CrewAssignmentResponse(
                            assignment.getId(),
                            assignment.getCrewMemberId(),
                            member.getFirstName(),
                            member.getLastName(),
                            assignment.getAssignedRole());
                })
                .sorted(Comparator.comparing(CrewAssignmentResponse::role)
                        .thenComparing(CrewAssignmentResponse::lastName)
                        .thenComparing(CrewAssignmentResponse::firstName)
                        .thenComparing(CrewAssignmentResponse::crewMemberId))
                .toList();
        return new ScheduleResponse(
                schedule.getId(),
                schedule.getFlightId(),
                flight.getFlightNumber(),
                flight.getOriginCityId(),
                flight.getDestinationCityId(),
                schedule.getDepartureAt(),
                schedule.getArrivalAt(),
                fareResponses,
                crewResponses);
    }

    private List<ScheduleResponse> toResponses(List<FlightSchedule> schedules) {
        if (schedules.isEmpty()) {
            return List.of();
        }
        List<UUID> scheduleIds = schedules.stream().map(FlightSchedule::getId).toList();
        Set<UUID> flightIds = schedules.stream()
                .map(FlightSchedule::getFlightId)
                .collect(Collectors.toSet());
        Map<UUID, Flight> flights = flightRepository.findAllById(flightIds).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));
        List<ScheduleCabinClass> allFares = scheduleCabinClassRepository
                .findByFlightScheduleIdIn(scheduleIds);
        Map<UUID, CabinClass> cabinClasses = cabinClassesFor(allFares);
        List<CrewAssignment> allAssignments = crewAssignmentRepository
                .findByFlightScheduleIdIn(scheduleIds);
        Set<UUID> crewMemberIds = allAssignments.stream()
                .map(CrewAssignment::getCrewMemberId)
                .collect(Collectors.toSet());
        Map<UUID, CrewMember> crewMembers = crewMemberRepository.findAllById(crewMemberIds).stream()
                .collect(Collectors.toMap(CrewMember::getId, Function.identity()));

        Map<UUID, List<ScheduleCabinClass>> faresBySchedule = allFares.stream()
                .collect(Collectors.groupingBy(ScheduleCabinClass::getFlightScheduleId));
        Map<UUID, List<CrewAssignment>> assignmentsBySchedule = allAssignments.stream()
                .collect(Collectors.groupingBy(CrewAssignment::getFlightScheduleId));

        List<ScheduleResponse> responses = new ArrayList<>();
        for (FlightSchedule schedule : schedules) {
            Flight flight = flights.get(schedule.getFlightId());
            responses.add(buildResponse(
                    schedule,
                    flight,
                    faresBySchedule.getOrDefault(schedule.getId(), List.of()),
                    assignmentsBySchedule.getOrDefault(schedule.getId(), List.of()),
                    cabinClasses,
                    crewMembers));
        }
        return responses;
    }

    private Map<UUID, CabinClass> cabinClassesFor(List<ScheduleCabinClass> fares) {
        Set<UUID> cabinClassIds = fares.stream()
                .map(ScheduleCabinClass::getCabinClassId)
                .collect(Collectors.toSet());
        return cabinClassRepository.findAllById(cabinClassIds).stream()
                .collect(Collectors.toMap(CabinClass::getId, Function.identity()));
    }
}
