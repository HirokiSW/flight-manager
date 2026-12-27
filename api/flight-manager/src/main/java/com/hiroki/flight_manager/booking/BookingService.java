package com.hiroki.flight_manager.booking;

import com.hiroki.flight_manager.booking.dto.BookingAddOnRequest;
import com.hiroki.flight_manager.booking.dto.BookingAddOnResponse;
import com.hiroki.flight_manager.booking.dto.BookingLegResponse;
import com.hiroki.flight_manager.booking.dto.BookingPassengerResponse;
import com.hiroki.flight_manager.booking.dto.BookingRequest;
import com.hiroki.flight_manager.booking.dto.BookingResponse;
import com.hiroki.flight_manager.catalog.AdditionalItem;
import com.hiroki.flight_manager.catalog.AdditionalItemRepository;
import com.hiroki.flight_manager.catalog.CabinClass;
import com.hiroki.flight_manager.catalog.CabinClassRepository;
import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.common.exception.BadRequestException;
import com.hiroki.flight_manager.common.exception.ConflictException;
import com.hiroki.flight_manager.flight.Flight;
import com.hiroki.flight_manager.flight.FlightRepository;
import com.hiroki.flight_manager.passenger.Passenger;
import com.hiroki.flight_manager.passenger.PassengerAccess;
import com.hiroki.flight_manager.passenger.PassengerRepository;
import com.hiroki.flight_manager.schedule.FlightSchedule;
import com.hiroki.flight_manager.schedule.FlightScheduleRepository;
import com.hiroki.flight_manager.schedule.ScheduleCabinClass;
import com.hiroki.flight_manager.schedule.ScheduleCabinClassRepository;
import com.hiroki.flight_manager.security.dto.AppUserPrincipal;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final Duration MINIMUM_LAYOVER = Duration.ofHours(1);
    private static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    private final BookingRepository bookingRepository;
    private final BookingSegmentRepository bookingSegmentRepository;
    private final BookingAdditionalItemRepository bookingAdditionalItemRepository;
    private final BookingReferenceGenerator bookingReferenceGenerator;
    private final BookingAccess bookingAccess;
    private final PassengerAccess passengerAccess;
    private final PassengerRepository passengerRepository;
    private final ScheduleCabinClassRepository scheduleCabinClassRepository;
    private final FlightScheduleRepository flightScheduleRepository;
    private final FlightRepository flightRepository;
    private final CabinClassRepository cabinClassRepository;
    private final AdditionalItemRepository additionalItemRepository;
    private final Clock clock;

    public BookingService(
            BookingRepository bookingRepository,
            BookingSegmentRepository bookingSegmentRepository,
            BookingAdditionalItemRepository bookingAdditionalItemRepository,
            BookingReferenceGenerator bookingReferenceGenerator,
            BookingAccess bookingAccess,
            PassengerAccess passengerAccess,
            PassengerRepository passengerRepository,
            ScheduleCabinClassRepository scheduleCabinClassRepository,
            FlightScheduleRepository flightScheduleRepository,
            FlightRepository flightRepository,
            CabinClassRepository cabinClassRepository,
            AdditionalItemRepository additionalItemRepository,
            Clock clock
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingSegmentRepository = bookingSegmentRepository;
        this.bookingAdditionalItemRepository = bookingAdditionalItemRepository;
        this.bookingReferenceGenerator = bookingReferenceGenerator;
        this.bookingAccess = bookingAccess;
        this.passengerAccess = passengerAccess;
        this.passengerRepository = passengerRepository;
        this.scheduleCabinClassRepository = scheduleCabinClassRepository;
        this.flightScheduleRepository = flightScheduleRepository;
        this.flightRepository = flightRepository;
        this.cabinClassRepository = cabinClassRepository;
        this.additionalItemRepository = additionalItemRepository;
        this.clock = clock;
    }

    @Transactional
    public BookingResponse createBooking(BookingRequest request, AppUserPrincipal me) {
        Passenger passenger = passengerAccess.findForWrite(request.passengerId(), me);

        Map<UUID, ScheduleCabinClass> faresById = new HashMap<>();
        List<UUID> sortedFareIds = new LinkedHashSet<>(request.legs()).stream().sorted().toList();
        for (UUID fareId : sortedFareIds) {
            ScheduleCabinClass fare = scheduleCabinClassRepository.findByIdForUpdate(fareId)
                    .orElseThrow(() -> new BadRequestException(
                            "Schedule cabin class not found: " + fareId));
            faresById.put(fareId, fare);
        }
        List<ScheduleCabinClass> fares = request.legs().stream()
                .map(faresById::get)
                .toList();

        Set<UUID> addOnItemIds = new LinkedHashSet<>();
        for (BookingAddOnRequest addOn : request.addOns()) {
            if (!addOnItemIds.add(addOn.itemId())) {
                throw new BadRequestException("Duplicate add-on item in request");
            }
        }
        Map<UUID, AdditionalItem> itemsById = additionalItemRepository.findAllById(addOnItemIds).stream()
                .collect(Collectors.toMap(AdditionalItem::getId, Function.identity()));
        for (UUID itemId : addOnItemIds) {
            if (!itemsById.containsKey(itemId)) {
                throw new BadRequestException("Additional item not found: " + itemId);
            }
        }

        Set<UUID> scheduleIds = fares.stream()
                .map(ScheduleCabinClass::getFlightScheduleId)
                .collect(Collectors.toSet());
        Map<UUID, FlightSchedule> schedulesById = flightScheduleRepository.findAllById(scheduleIds).stream()
                .collect(Collectors.toMap(FlightSchedule::getId, Function.identity()));
        Set<UUID> flightIds = schedulesById.values().stream()
                .map(FlightSchedule::getFlightId)
                .collect(Collectors.toSet());
        Map<UUID, Flight> flightsById = flightRepository.findAllById(flightIds).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));

        Instant now = clock.instant();
        List<LegData> legs = new ArrayList<>();
        Set<UUID> seenScheduleIds = new HashSet<>();
        for (ScheduleCabinClass fare : fares) {
            FlightSchedule schedule = schedulesById.get(fare.getFlightScheduleId());
            Flight flight = flightsById.get(schedule.getFlightId());
            if (!schedule.getDepartureAt().isAfter(now)) {
                throw new ConflictException(
                        "FLIGHT_DEPARTED",
                        "Flight " + flight.getFlightNumber() + " has already departed");
            }
            if (!seenScheduleIds.add(schedule.getId())) {
                throw new ConflictException(
                        "DUPLICATE_SCHEDULE",
                        "The same flight schedule cannot be booked more than once");
            }
            legs.add(new LegData(fare, schedule, flight));
        }

        for (int i = 1; i < legs.size(); i++) {
            LegData previous = legs.get(i - 1);
            LegData next = legs.get(i);
            if (!previous.flight().getDestinationCityId().equals(next.flight().getOriginCityId())) {
                throw new ConflictException(
                        "CITY_CONTINUITY",
                        "Connecting flights must depart from the previous destination city");
            }
            Duration layover = Duration.between(
                    previous.schedule().getArrivalAt(), next.schedule().getDepartureAt());
            if (layover.compareTo(MINIMUM_LAYOVER) < 0) {
                throw new ConflictException(
                        "LAYOVER_TOO_SHORT",
                        "Connecting flights must have at least 1 hour between arrival and departure");
            }
        }

        for (UUID itemId : addOnItemIds) {
            AdditionalItem item = itemsById.get(itemId);
            if (!item.isActive()) {
                throw new ConflictException(
                        "ADDON_INACTIVE",
                        "Additional item is not active: " + item.getDescription());
            }
        }

        List<UUID> fareIds = fares.stream().map(ScheduleCabinClass::getId).toList();
        Map<UUID, Long> confirmedCounts = new HashMap<>();
        for (Object[] row : scheduleCabinClassRepository
                .countConfirmedBookingsByScheduleCabinClassIds(fareIds)) {
            confirmedCounts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        for (ScheduleCabinClass fare : fares) {
            long booked = confirmedCounts.getOrDefault(fare.getId(), 0L);
            if (booked >= fare.getSeatCapacity()) {
                throw new ConflictException(
                        "INSUFFICIENT_CAPACITY",
                        "No seats left for the selected cabin class");
            }
        }

        String reference = bookingReferenceGenerator.generate(now);
        Booking booking = new Booking(
                UUID.randomUUID(),
                passenger.getId(),
                reference,
                now,
                BookingStatus.CONFIRMED,
                null,
                ZERO_AMOUNT);
        bookingRepository.saveAndFlush(booking);

        List<BookingSegment> segments = new ArrayList<>();
        for (int i = 0; i < legs.size(); i++) {
            LegData leg = legs.get(i);
            segments.add(new BookingSegment(
                    UUID.randomUUID(),
                    booking.getId(),
                    leg.fare().getId(),
                    i + 1,
                    leg.fare().getFarePrice()));
        }
        bookingSegmentRepository.saveAllAndFlush(segments);

        List<BookingAdditionalItem> addOns = new ArrayList<>();
        for (BookingAddOnRequest addOn : request.addOns()) {
            AdditionalItem item = itemsById.get(addOn.itemId());
            addOns.add(new BookingAdditionalItem(
                    UUID.randomUUID(),
                    booking.getId(),
                    item.getId(),
                    addOn.quantity(),
                    item.getUnitPrice()));
        }
        if (!addOns.isEmpty()) {
            bookingAdditionalItemRepository.saveAllAndFlush(addOns);
        }

        return toResponses(List.of(booking)).get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> listBookings(
            UUID passengerId,
            BookingStatus status,
            LocalDate date,
            Pageable pageable,
            AppUserPrincipal me
    ) {
        Instant fromTime = date == null ? null : date.atStartOfDay(MANILA).toInstant();
        Instant toTime = date == null ? null : date.plusDays(1).atStartOfDay(MANILA).toInstant();
        UUID ownerId = me.isAdmin() ? null : me.id();
        Specification<Booking> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (ownerId != null) {
                Subquery<UUID> ownedPassengerIds = query.subquery(UUID.class);
                Root<Passenger> passenger = ownedPassengerIds.from(Passenger.class);
                ownedPassengerIds.select(passenger.get("id"))
                        .where(cb.equal(passenger.get("userId"), ownerId));
                predicates.add(root.get("passengerId").in(ownedPassengerIds));
            }
            if (passengerId != null) {
                predicates.add(cb.equal(root.get("passengerId"), passengerId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("bookedAt"), fromTime));
            }
            if (toTime != null) {
                predicates.add(cb.lessThan(root.get("bookedAt"), toTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Order.desc("bookedAt"), Sort.Order.desc("id")));
        Page<Booking> page = bookingRepository.findAll(specification, sorted);
        return new PageResponse<>(
                toResponses(page.getContent()),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(UUID id, AppUserPrincipal me) {
        Booking booking = bookingAccess.findForRead(id, me);
        return toResponses(List.of(booking)).get(0);
    }

    @Transactional
    public BookingResponse cancelBooking(UUID id, AppUserPrincipal me) {
        Booking booking = bookingAccess.findForUpdate(id, me);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException(
                    "BOOKING_ALREADY_CANCELLED", "Booking has already been cancelled");
        }

        Instant now = clock.instant();
        List<BookingSegment> segments = bookingSegmentRepository
                .findByBookingIdInOrderByLegOrderAsc(List.of(id));
        Map<UUID, ScheduleCabinClass> fares = scheduleCabinClassRepository
                .findAllById(segments.stream()
                        .map(BookingSegment::getScheduleCabinClassId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(ScheduleCabinClass::getId, Function.identity()));
        Map<UUID, FlightSchedule> schedules = flightScheduleRepository
                .findAllById(fares.values().stream()
                        .map(ScheduleCabinClass::getFlightScheduleId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(FlightSchedule::getId, Function.identity()));
        Instant earliestDeparture = segments.stream()
                .map(segment -> fares.get(segment.getScheduleCabinClassId()))
                .map(fare -> schedules.get(fare.getFlightScheduleId()))
                .map(FlightSchedule::getDepartureAt)
                .min(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("Booking has no segments"));

        if (Duration.between(now, earliestDeparture).compareTo(Duration.ofHours(24)) < 0) {
            throw new ConflictException(
                    "CANCELLATION_WINDOW_CLOSED",
                    "Bookings cannot be cancelled less than 24 hours before departure");
        }

        BigDecimal total = ZERO_AMOUNT;
        for (BookingSegment segment : segments) {
            total = total.add(segment.getSegmentCost());
        }
        for (BookingAdditionalItem addOn : bookingAdditionalItemRepository
                .findByBookingIdIn(List.of(id))) {
            total = total.add(addOn.getUnitPriceAtBooking()
                    .multiply(BigDecimal.valueOf(addOn.getQuantity())));
        }

        boolean graceEligible = Duration.between(booking.getBookedAt(), earliestDeparture)
                        .compareTo(Duration.ofDays(7)) >= 0
                && Duration.between(booking.getBookedAt(), now)
                        .compareTo(Duration.ofHours(24)) <= 0;
        BigDecimal refundAmount;
        if (graceEligible) {
            refundAmount = total.setScale(2, RoundingMode.UNNECESSARY);
        } else {
            refundAmount = total.multiply(new BigDecimal("0.50"))
                    .setScale(0, RoundingMode.CEILING)
                    .setScale(2, RoundingMode.UNNECESSARY);
        }

        booking.cancel(now, refundAmount);
        bookingRepository.saveAndFlush(booking);
        return toResponses(List.of(booking)).get(0);
    }

    private List<BookingResponse> toResponses(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Set<UUID> passengerIds = bookings.stream()
                .map(Booking::getPassengerId)
                .collect(Collectors.toSet());
        Map<UUID, Passenger> passengers = passengerRepository.findAllById(passengerIds).stream()
                .collect(Collectors.toMap(Passenger::getId, Function.identity()));

        List<BookingSegment> allSegments = bookingSegmentRepository
                .findByBookingIdInOrderByLegOrderAsc(bookingIds);
        Map<UUID, List<BookingSegment>> segmentsByBooking = allSegments.stream()
                .collect(Collectors.groupingBy(BookingSegment::getBookingId));
        Set<UUID> fareIds = allSegments.stream()
                .map(BookingSegment::getScheduleCabinClassId)
                .collect(Collectors.toSet());
        Map<UUID, ScheduleCabinClass> fares = scheduleCabinClassRepository.findAllById(fareIds).stream()
                .collect(Collectors.toMap(ScheduleCabinClass::getId, Function.identity()));
        Set<UUID> scheduleIds = fares.values().stream()
                .map(ScheduleCabinClass::getFlightScheduleId)
                .collect(Collectors.toSet());
        Map<UUID, FlightSchedule> schedules = flightScheduleRepository.findAllById(scheduleIds).stream()
                .collect(Collectors.toMap(FlightSchedule::getId, Function.identity()));
        Set<UUID> flightIds = schedules.values().stream()
                .map(FlightSchedule::getFlightId)
                .collect(Collectors.toSet());
        Map<UUID, Flight> flights = flightRepository.findAllById(flightIds).stream()
                .collect(Collectors.toMap(Flight::getId, Function.identity()));
        Set<UUID> cabinClassIds = fares.values().stream()
                .map(ScheduleCabinClass::getCabinClassId)
                .collect(Collectors.toSet());
        Map<UUID, CabinClass> cabinClasses = cabinClassRepository.findAllById(cabinClassIds).stream()
                .collect(Collectors.toMap(CabinClass::getId, Function.identity()));

        List<BookingAdditionalItem> allAddOns = bookingAdditionalItemRepository
                .findByBookingIdIn(bookingIds);
        Map<UUID, List<BookingAdditionalItem>> addOnsByBooking = allAddOns.stream()
                .collect(Collectors.groupingBy(BookingAdditionalItem::getBookingId));
        Set<UUID> itemIds = allAddOns.stream()
                .map(BookingAdditionalItem::getAdditionalItemId)
                .collect(Collectors.toSet());
        Map<UUID, AdditionalItem> items = additionalItemRepository.findAllById(itemIds).stream()
                .collect(Collectors.toMap(AdditionalItem::getId, Function.identity()));

        List<BookingResponse> responses = new ArrayList<>();
        for (Booking booking : bookings) {
            Passenger passenger = passengers.get(booking.getPassengerId());
            BookingPassengerResponse passengerResponse = new BookingPassengerResponse(
                    passenger.getId(),
                    passenger.getFirstName(),
                    passenger.getLastName(),
                    passenger.getMiddleInitial(),
                    passenger.getBirthDate(),
                    passenger.getGender());

            List<BookingLegResponse> legResponses = segmentsByBooking
                    .getOrDefault(booking.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(BookingSegment::getLegOrder))
                    .map(segment -> {
                        ScheduleCabinClass fare = fares.get(segment.getScheduleCabinClassId());
                        FlightSchedule schedule = schedules.get(fare.getFlightScheduleId());
                        Flight flight = flights.get(schedule.getFlightId());
                        CabinClass cabinClass = cabinClasses.get(fare.getCabinClassId());
                        return new BookingLegResponse(
                                segment.getId(),
                                segment.getLegOrder(),
                                fare.getId(),
                                schedule.getId(),
                                flight.getFlightNumber(),
                                cabinClass.getId(),
                                cabinClass.getName(),
                                flight.getOriginCityId(),
                                flight.getDestinationCityId(),
                                schedule.getDepartureAt(),
                                schedule.getArrivalAt(),
                                segment.getSegmentCost());
                    })
                    .toList();

            List<BookingAddOnResponse> addOnResponses = addOnsByBooking
                    .getOrDefault(booking.getId(), List.of()).stream()
                    .map(addOn -> {
                        AdditionalItem item = items.get(addOn.getAdditionalItemId());
                        BigDecimal lineTotal = addOn.getUnitPriceAtBooking()
                                .multiply(BigDecimal.valueOf(addOn.getQuantity()));
                        return new BookingAddOnResponse(
                                addOn.getId(),
                                item.getId(),
                                item.getDescription(),
                                addOn.getQuantity(),
                                addOn.getUnitPriceAtBooking(),
                                lineTotal);
                    })
                    .sorted(Comparator.comparing(BookingAddOnResponse::description)
                            .thenComparing(BookingAddOnResponse::additionalItemId))
                    .toList();

            BigDecimal totalCost = ZERO_AMOUNT;
            for (BookingLegResponse leg : legResponses) {
                totalCost = totalCost.add(leg.segmentCost());
            }
            for (BookingAddOnResponse addOn : addOnResponses) {
                totalCost = totalCost.add(addOn.lineTotal());
            }

            responses.add(new BookingResponse(
                    booking.getId(),
                    booking.getBookingReference(),
                    booking.getStatus(),
                    passengerResponse,
                    legResponses,
                    addOnResponses,
                    totalCost,
                    booking.getBookedAt(),
                    booking.getCancelledAt(),
                    booking.getRefundAmount()));
        }
        return responses;
    }

    private record LegData(ScheduleCabinClass fare, FlightSchedule schedule, Flight flight) {
    }
}
