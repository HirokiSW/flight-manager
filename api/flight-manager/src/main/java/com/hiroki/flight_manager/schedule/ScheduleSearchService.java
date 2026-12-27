package com.hiroki.flight_manager.schedule;

import com.hiroki.flight_manager.catalog.CabinClass;
import com.hiroki.flight_manager.catalog.CabinClassRepository;
import com.hiroki.flight_manager.city.City;
import com.hiroki.flight_manager.city.CityRepository;
import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.common.exception.BadRequestException;
import com.hiroki.flight_manager.flight.Flight;
import com.hiroki.flight_manager.flight.FlightRepository;
import com.hiroki.flight_manager.schedule.dto.ScheduleSearchResponse;
import com.hiroki.flight_manager.schedule.dto.SearchFareResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleSearchService {

    private static final UUID NO_CITY_FILTER = new UUID(0L, 0L);

    private final CityRepository cityRepository;
    private final FlightRepository flightRepository;
    private final FlightScheduleRepository flightScheduleRepository;
    private final ScheduleCabinClassRepository scheduleCabinClassRepository;
    private final CabinClassRepository cabinClassRepository;
    private final Clock clock;

    public ScheduleSearchService(
            CityRepository cityRepository,
            FlightRepository flightRepository,
            FlightScheduleRepository flightScheduleRepository,
            ScheduleCabinClassRepository scheduleCabinClassRepository,
            CabinClassRepository cabinClassRepository,
            Clock clock
    ) {
        this.cityRepository = cityRepository;
        this.flightRepository = flightRepository;
        this.flightScheduleRepository = flightScheduleRepository;
        this.scheduleCabinClassRepository = scheduleCabinClassRepository;
        this.cabinClassRepository = cabinClassRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ScheduleSearchResponse> searchSchedules(
            UUID originCityId,
            UUID destinationCityId,
            LocalDate date,
            Pageable pageable
    ) {
        City origin = cityRepository.findById(originCityId)
                .orElseThrow(() -> new BadRequestException("Origin city not found"));
        if (destinationCityId != null) {
            cityRepository.findById(destinationCityId)
                    .orElseThrow(() -> new BadRequestException("Destination city not found"));
        }

        ZoneId originZone = ZoneId.of(origin.getTimezone());
        Instant from = Instant.EPOCH;
        Instant to = Instant.EPOCH;
        if (date != null) {
            from = date.atStartOfDay(originZone).toInstant();
            to = date.plusDays(1).atStartOfDay(originZone).toInstant();
        }

        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        Page<FlightSchedule> page = flightScheduleRepository.search(
                originCityId,
                destinationCityId != null,
                destinationCityId != null ? destinationCityId : NO_CITY_FILTER,
                clock.instant(),
                date != null,
                from,
                to,
                unsorted);

        return new PageResponse<>(
                toResponses(page.getContent()),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private List<ScheduleSearchResponse> toResponses(List<FlightSchedule> schedules) {
        if (schedules.isEmpty()) {
            return List.of();
        }
        List<UUID> scheduleIds = schedules.stream().map(FlightSchedule::getId).toList();
        List<ScheduleCabinClass> allFares = scheduleCabinClassRepository
                .findByFlightScheduleIdIn(scheduleIds);
        Map<UUID, CabinClass> cabinClasses = cabinClassesFor(allFares);
        Map<UUID, Long> bookedSeatsByFare = bookedSeatsByFare(allFares);
        Map<UUID, Flight> flights = flightRepository.findAllById(
                        schedules.stream().map(FlightSchedule::getFlightId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));
        Map<UUID, List<ScheduleCabinClass>> faresBySchedule = allFares.stream()
                .collect(Collectors.groupingBy(ScheduleCabinClass::getFlightScheduleId));

        List<ScheduleSearchResponse> responses = new ArrayList<>();
        for (FlightSchedule schedule : schedules) {
            Flight flight = flights.get(schedule.getFlightId());
            List<ScheduleCabinClass> fares = faresBySchedule.getOrDefault(schedule.getId(), List.of());
            List<SearchFareResponse> fareResponses = fares.stream()
                    .map(fare -> {
                        CabinClass cabinClass = cabinClasses.get(fare.getCabinClassId());
                        return new SearchFareResponse(
                                fare.getId(),
                                fare.getCabinClassId(),
                                cabinClass.getName(),
                                fare.getFarePrice(),
                                seatsLeft(fare, bookedSeatsByFare));
                    })
                    .sorted(Comparator.comparing(SearchFareResponse::cabinClassName)
                            .thenComparing(SearchFareResponse::cabinClassId))
                    .toList();
            responses.add(new ScheduleSearchResponse(
                    schedule.getId(),
                    schedule.getFlightId(),
                    flight.getFlightNumber(),
                    flight.getOriginCityId(),
                    flight.getDestinationCityId(),
                    schedule.getDepartureAt(),
                    schedule.getArrivalAt(),
                    Duration.between(schedule.getDepartureAt(), schedule.getArrivalAt()).toMinutes(),
                    fareResponses));
        }
        return responses;
    }

    private Map<UUID, CabinClass> cabinClassesFor(List<ScheduleCabinClass> fares) {
        List<UUID> cabinClassIds = fares.stream()
                .map(ScheduleCabinClass::getCabinClassId)
                .distinct()
                .toList();
        return cabinClassRepository.findAllById(cabinClassIds).stream()
                .collect(Collectors.toMap(CabinClass::getId, Function.identity()));
    }

    private Map<UUID, Long> bookedSeatsByFare(List<ScheduleCabinClass> fares) {
        if (fares.isEmpty()) {
            return Map.of();
        }
        List<UUID> fareIds = fares.stream()
                .map(ScheduleCabinClass::getId)
                .distinct()
                .toList();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : scheduleCabinClassRepository
                .countConfirmedBookingsByScheduleCabinClassIds(fareIds)) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private int seatsLeft(ScheduleCabinClass fare, Map<UUID, Long> bookedSeatsByFare) {
        long booked = bookedSeatsByFare.getOrDefault(fare.getId(), 0L);
        long seatsLeft = Math.max(0L, (long) fare.getSeatCapacity() - booked);
        return (int) seatsLeft;
    }
}
