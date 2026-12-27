package com.hiroki.flight_manager.booking;

import com.hiroki.flight_manager.booking.dto.BookingRequest;
import com.hiroki.flight_manager.booking.dto.BookingResponse;
import com.hiroki.flight_manager.common.dto.PageResponse;
import com.hiroki.flight_manager.security.AccessRules;
import com.hiroki.flight_manager.security.CurrentUser;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final CurrentUser currentUser;

    public BookingController(BookingService bookingService, CurrentUser currentUser) {
        this.bookingService = bookingService;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(AccessRules.CUSTOMER)
    public BookingResponse createBooking(@Valid @RequestBody BookingRequest request) {
        return bookingService.createBooking(request, currentUser.require());
    }

    @GetMapping
    public PageResponse<BookingResponse> listBookings(
            @RequestParam(required = false) UUID passengerId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) LocalDate date,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return bookingService.listBookings(
                passengerId, status, date, pageable, currentUser.require());
    }

    @GetMapping("/{id}")
    public BookingResponse getBooking(@PathVariable UUID id) {
        return bookingService.getBooking(id, currentUser.require());
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancelBooking(@PathVariable UUID id) {
        return bookingService.cancelBooking(id, currentUser.require());
    }
}
